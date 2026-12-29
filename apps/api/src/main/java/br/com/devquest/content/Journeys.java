package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Jornadas do painel: trilhas em ordem, para quem quer um caminho pronto. */
@Service
class Journeys {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    Journeys(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    record AdminJourney(UUID id, String slug, String title, String description, PublicationStatus status,
            List<UUID> pathIds) {
    }

    record JourneyInput(
            @NotNull(message = CatalogText.INVALID_SLUG)
            @Pattern(regexp = CatalogText.SLUG, message = CatalogText.INVALID_SLUG)
            @Size(max = CatalogText.MAX_SLUG, message = CatalogText.INVALID_SLUG)
            String slug,

            @NotBlank(message = CatalogText.INVALID_TITLE)
            @Size(max = CatalogText.MAX_TITLE, message = CatalogText.INVALID_TITLE)
            String title,

            @Size(max = CatalogText.MAX_DESCRIPTION, message = CatalogText.LONG_DESCRIPTION)
            String description,

            @NotNull(message = CatalogText.REQUIRED_OPTION) PublicationStatus status,

            @NotEmpty(message = "Escolha ao menos uma trilha.") List<@NotNull UUID> pathIds) {

        JourneyInput {
            slug = CatalogText.strip(slug);
            title = CatalogText.strip(title);
            description = CatalogText.stripToEmpty(description);
        }
    }

    List<AdminJourney> list() {
        return jdbc.sql("""
                        SELECT id, slug, title, description, status,
                          ARRAY(SELECT path_id FROM journey_paths WHERE journey_id = journeys.id ORDER BY position)
                            AS path_ids
                        FROM journeys ORDER BY title, id""")
                .query((row, index) -> new AdminJourney(
                        row.getObject("id", UUID.class),
                        row.getString("slug"),
                        row.getString("title"),
                        row.getString("description"),
                        PublicationStatus.valueOf(row.getString("status")),
                        List.of((UUID[]) row.getArray("path_ids").getArray())))
                .list();
    }

    @Transactional
    AdminJourney create(JourneyInput input, UUID actor) {
        checkPaths(input.pathIds());
        UUID id;
        try {
            id = jdbc.sql("""
                            INSERT INTO journeys (slug, title, description, status)
                            VALUES (:slug, :title, :description, :status) RETURNING id""")
                    .param("slug", input.slug())
                    .param("title", input.title())
                    .param("description", input.description())
                    .param("status", input.status().name())
                    .query(UUID.class).single();
        } catch (DuplicateKeyException ex) {
            throw CatalogText.slugTaken();
        }
        savePaths(id, input.pathIds());
        return changed("JOURNEY_CREATED", id, input, actor);
    }

    @Transactional
    AdminJourney update(UUID id, JourneyInput input, UUID actor) {
        checkPaths(input.pathIds());
        int rows;
        try {
            rows = jdbc.sql("""
                            UPDATE journeys SET slug = :slug, title = :title, description = :description,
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
        jdbc.sql("DELETE FROM journey_paths WHERE journey_id = :id").param("id", id).update();
        savePaths(id, input.pathIds());
        return changed("JOURNEY_UPDATED", id, input, actor);
    }

    private void checkPaths(List<UUID> pathIds) {
        if (new HashSet<>(pathIds).size() != pathIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PATH_REPEATED", "Cada trilha entra uma vez só na jornada.");
        }
        Paths.requireExisting(jdbc, pathIds);
    }

    private void savePaths(UUID id, List<UUID> pathIds) {
        for (int i = 0; i < pathIds.size(); i++) {
            jdbc.sql("INSERT INTO journey_paths (journey_id, path_id, position) VALUES (:id, :path, :position)")
                    .param("id", id)
                    .param("path", pathIds.get(i))
                    .param("position", i + 1)
                    .update();
        }
    }

    private AdminJourney changed(String action, UUID id, JourneyInput input, UUID actor) {
        events.publishEvent(new ContentChanged(actor, action, "JOURNEY", id,
                Map.of("title", input.title(), "status", input.status().name())));
        return new AdminJourney(id, input.slug(), input.title(), input.description(), input.status(),
                input.pathIds());
    }
}
