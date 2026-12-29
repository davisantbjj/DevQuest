package br.com.devquest.content;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Áreas do painel, como "Programação" e "Banco de dados". */
@Service
class Areas {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    Areas(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    record AdminArea(UUID id, String slug, String title, String description, PublicationStatus status) {
    }

    record AreaInput(
            @NotNull(message = CatalogText.INVALID_SLUG)
            @Pattern(regexp = CatalogText.SLUG, message = CatalogText.INVALID_SLUG)
            @Size(max = CatalogText.MAX_SLUG, message = CatalogText.INVALID_SLUG)
            String slug,

            @NotBlank(message = CatalogText.INVALID_TITLE)
            @Size(max = CatalogText.MAX_TITLE, message = CatalogText.INVALID_TITLE)
            String title,

            @Size(max = CatalogText.MAX_DESCRIPTION, message = CatalogText.LONG_DESCRIPTION)
            String description,

            @NotNull(message = CatalogText.REQUIRED_OPTION) PublicationStatus status) {

        AreaInput {
            slug = CatalogText.strip(slug);
            title = CatalogText.strip(title);
            description = CatalogText.stripToEmpty(description);
        }
    }

    List<AdminArea> list() {
        return jdbc.sql("SELECT id, slug, title, description, status FROM learning_areas ORDER BY title, id")
                .query(AdminArea.class).list();
    }

    @Transactional
    AdminArea create(AreaInput input, UUID actor) {
        UUID id;
        try {
            id = jdbc.sql("""
                            INSERT INTO learning_areas (slug, title, description, status)
                            VALUES (:slug, :title, :description, :status) RETURNING id""")
                    .param("slug", input.slug())
                    .param("title", input.title())
                    .param("description", input.description())
                    .param("status", input.status().name())
                    .query(UUID.class).single();
        } catch (DuplicateKeyException ex) {
            throw CatalogText.slugTaken();
        }
        return changed("AREA_CREATED", id, input, actor);
    }

    @Transactional
    AdminArea update(UUID id, AreaInput input, UUID actor) {
        int rows;
        try {
            rows = jdbc.sql("""
                            UPDATE learning_areas SET slug = :slug, title = :title, description = :description,
                              status = :status
                            WHERE id = :id""")
                    .param("slug", input.slug())
                    .param("title", input.title())
                    .param("description", input.description())
                    .param("status", input.status().name())
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException ex) {
            throw CatalogText.slugTaken();
        }
        if (rows == 0) {
            throw CatalogText.notFound();
        }
        return changed("AREA_UPDATED", id, input, actor);
    }

    private AdminArea changed(String action, UUID id, AreaInput input, UUID actor) {
        events.publishEvent(new ContentChanged(actor, action, "AREA", id,
                Map.of("title", input.title(), "status", input.status().name())));
        return new AdminArea(id, input.slug(), input.title(), input.description(), input.status());
    }
}
