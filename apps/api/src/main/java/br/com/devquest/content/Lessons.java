package br.com.devquest.content;

import br.com.devquest.content.LessonIndex.AdminLesson;
import br.com.devquest.shared.error.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A lição como item da trilha: lugar, pré-requisitos e arquivamento. O conteúdo fica em LessonVersions. */
@Service
class Lessons {

    private final JdbcClient jdbc;
    private final Paths paths;
    private final LessonIndex index;
    private final LessonOrder order;
    private final Assets assets;
    private final ApplicationEventPublisher events;

    Lessons(JdbcClient jdbc, Paths paths, LessonIndex index, LessonOrder order, Assets assets,
            ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.paths = paths;
        this.index = index;
        this.order = order;
        this.assets = assets;
        this.events = events;
    }

    /** Nasce no fim da unidade, com o rascunho da versão 1. */
    @Transactional
    AdminLesson create(UUID unitId, String title, UUID actor) {
        UUID pathId = paths.lockPathOfUnit(unitId);
        UUID id = jdbc.sql("""
                        INSERT INTO lessons (unit_id, position)
                        SELECT :unit, coalesce(max(position), 0) + 1 FROM lessons WHERE unit_id = :unit
                        RETURNING id""")
                .param("unit", unitId)
                .query(UUID.class).single();
        jdbc.sql("INSERT INTO lesson_versions (lesson_id, version, title, author_id) VALUES (:id, 1, :title, :author)")
                .param("id", id)
                .param("title", title)
                .param("author", actor)
                .update();
        paths.touch(pathId);
        publish(actor, "LESSON_CREATED", id, title);
        return index.get(id);
    }

    @Transactional
    AdminLesson setPrerequisites(UUID id, List<UUID> prerequisites, UUID actor) {
        UUID pathId = paths.lockPathOfLesson(id);
        Set<UUID> wanted = new HashSet<>(prerequisites);
        if (wanted.contains(id)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PREREQUISITE_CYCLE",
                    "Uma lição não pode exigir ela mesma.");
        }
        if (!wanted.isEmpty()) {
            // FOR SHARE: nenhuma delas pode ser apagada até o fim desta transação.
            int found = jdbc.sql("SELECT id FROM lessons WHERE id IN (:ids) FOR SHARE").param("ids", wanted)
                    .query(UUID.class).list().size();
            if (found != wanted.size()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "LESSON_NOT_FOUND",
                        "Uma das lições escolhidas não existe.");
            }
        }
        jdbc.sql("DELETE FROM lesson_prerequisites WHERE lesson_id = :id").param("id", id).update();
        for (UUID prerequisite : wanted) {
            jdbc.sql("INSERT INTO lesson_prerequisites (lesson_id, prerequisite_lesson_id) VALUES (:id, :needed)")
                    .param("id", id)
                    .param("needed", prerequisite)
                    .update();
        }
        order.requireNoCycle();
        paths.touch(pathId);
        AdminLesson lesson = index.get(id);
        publish(actor, "LESSON_PREREQUISITES_CHANGED", id, lesson.title());
        return lesson;
    }

    /** Sai do ar, e as versões continuam guardadas. Publicar uma versão nova traz a lição de volta. */
    @Transactional
    void archive(UUID id, UUID actor) {
        UUID pathId = paths.lockPathOfLesson(id);
        AdminLesson lesson = index.get(id);
        if (lesson.archived()) {
            return;
        }
        jdbc.sql("UPDATE lessons SET archived_at = now() WHERE id = :id").param("id", id).update();
        jdbc.sql("""
                        UPDATE lesson_versions SET status = 'ARCHIVED', updated_at = now()
                        WHERE lesson_id = :id AND status = 'PUBLISHED'""").param("id", id).update();
        paths.touch(pathId);
        publish(actor, "LESSON_ARCHIVED", id, lesson.title());
    }

    /** Só apaga o que nunca saiu do rascunho; o resto tem histórico e só pode ser arquivado. */
    @Transactional
    void delete(UUID id, UUID actor) {
        UUID pathId = paths.lockPathOfLesson(id);
        jdbc.sql("SELECT id FROM lessons WHERE id = :id FOR UPDATE").param("id", id).query(UUID.class).single();
        AdminLesson lesson = index.get(id);
        boolean reviewed = jdbc.sql("""
                        SELECT EXISTS (SELECT FROM content_reviews r
                          JOIN lesson_versions v ON v.id = r.lesson_version_id WHERE v.lesson_id = :id)""")
                .param("id", id).query(Boolean.class).single();
        if (reviewed || lesson.versions().size() > 1 || lesson.versions().getFirst().status() != VersionStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "LESSON_HAS_HISTORY",
                    "Esta lição já passou por revisão, por isso não pode ser apagada. Ela pode ser arquivada.");
        }
        boolean required = jdbc.sql("""
                        SELECT EXISTS (SELECT FROM lesson_prerequisites WHERE prerequisite_lesson_id = :id)""")
                .param("id", id).query(Boolean.class).single();
        if (required) {
            throw new ApiException(HttpStatus.CONFLICT, "LESSON_REQUIRED",
                    "Outra lição exige esta. Tire o pré-requisito antes de apagar.");
        }
        assets.deleteAllOf(id);
        jdbc.sql("DELETE FROM lesson_versions WHERE lesson_id = :id").param("id", id).update();
        jdbc.sql("DELETE FROM lessons WHERE id = :id").param("id", id).update();
        paths.touch(pathId);
        publish(actor, "LESSON_DELETED", id, lesson.title());
    }

    private void publish(UUID actor, String action, UUID id, String title) {
        events.publishEvent(new ContentChanged(actor, action, "LESSON", id, Map.of("title", title)));
    }
}
