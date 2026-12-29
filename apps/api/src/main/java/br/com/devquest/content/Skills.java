package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Habilidades, como "Laços de repetição". Ligam as questões ao desempenho do aluno por assunto. */
@Service
class Skills {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    Skills(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    record Skill(UUID id, String code, String name, UUID areaId) {
    }

    record SkillInput(
            @NotNull(message = CatalogText.INVALID_SLUG)
            @Pattern(regexp = CatalogText.SLUG, message = CatalogText.INVALID_SLUG)
            @Size(max = CatalogText.MAX_SLUG, message = CatalogText.INVALID_SLUG)
            String code,

            @NotBlank(message = INVALID_NAME)
            @Size(max = 100, message = INVALID_NAME)
            String name,

            @NotNull(message = CatalogText.REQUIRED_OPTION) UUID areaId) {

        private static final String INVALID_NAME = "Escreva um nome de até 100 letras.";

        SkillInput {
            code = CatalogText.strip(code);
            name = CatalogText.strip(name);
        }
    }

    List<Skill> list() {
        return jdbc.sql("SELECT id, code, name, area_id FROM skills ORDER BY name, id").query(Skill.class).list();
    }

    @Transactional
    Skill create(SkillInput input, UUID actor) {
        requireArea(input.areaId());
        try {
            UUID id = jdbc.sql("INSERT INTO skills (code, name, area_id) VALUES (:code, :name, :area) RETURNING id")
                    .param("code", input.code())
                    .param("name", input.name())
                    .param("area", input.areaId())
                    .query(UUID.class).single();
            return changed("SKILL_CREATED", id, input, actor);
        } catch (DuplicateKeyException ex) {
            throw codeTaken();
        }
    }

    @Transactional
    Skill update(UUID id, SkillInput input, UUID actor) {
        requireArea(input.areaId());
        int rows;
        try {
            rows = jdbc.sql("UPDATE skills SET code = :code, name = :name, area_id = :area WHERE id = :id")
                    .param("code", input.code())
                    .param("name", input.name())
                    .param("area", input.areaId())
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException ex) {
            throw codeTaken();
        }
        if (rows == 0) {
            throw CatalogText.notFound();
        }
        return changed("SKILL_UPDATED", id, input, actor);
    }

    private void requireArea(UUID areaId) {
        boolean exists = jdbc.sql("SELECT EXISTS (SELECT FROM learning_areas WHERE id = :id)")
                .param("id", areaId).query(Boolean.class).single();
        if (!exists) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AREA_NOT_FOUND", "A área escolhida não existe.");
        }
    }

    private static ApiException codeTaken() {
        return new ApiException(HttpStatus.CONFLICT, "CODE_TAKEN", "Já existe uma habilidade com este código.");
    }

    private Skill changed(String action, UUID id, SkillInput input, UUID actor) {
        events.publishEvent(new ContentChanged(actor, action, "SKILL", id, Map.of("title", input.name())));
        return new Skill(id, input.code(), input.name(), input.areaId());
    }
}
