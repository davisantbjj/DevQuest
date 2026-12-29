package br.com.devquest.content;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Lê as lições como o painel as lista: com as versões, sem o conteúdo delas. */
@Repository
class LessonIndex {

    private final JdbcClient jdbc;

    LessonIndex(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** O título é o da versão mais nova, que é a primeira da lista. */
    record AdminLesson(UUID id, String title, boolean archived, List<UUID> prerequisiteLessonIds,
            List<VersionSummary> versions) {
    }

    record VersionSummary(UUID id, int version, VersionStatus status, Instant updatedAt) {
    }

    private record LessonRow(UUID id, UUID unitId, boolean archived, String title) {
    }

    private record PrerequisiteRow(UUID lessonId, UUID prerequisiteLessonId) {
    }

    AdminLesson get(UUID id) {
        return load("l.id = :id", id).values().stream().flatMap(List::stream).findFirst()
                .orElseThrow(CatalogText::notFound);
    }

    /** As lições de cada unidade, em ordem. Sem trilha, as de todas. */
    Map<UUID, List<AdminLesson>> byUnit(UUID pathId) {
        return load("m.path_id = :id OR CAST(:id AS uuid) IS NULL", pathId);
    }

    private Map<UUID, List<AdminLesson>> load(String filter, UUID id) {
        String from = " FROM lessons l JOIN units u ON u.id = l.unit_id JOIN modules m ON m.id = u.module_id ";
        String where = " WHERE (" + filter + ") ";
        Map<UUID, List<VersionSummary>> versions = new HashMap<>();
        jdbc.sql("SELECT v.lesson_id, v.id, v.version, v.status, v.updated_at" + from
                        + "JOIN lesson_versions v ON v.lesson_id = l.id" + where + "ORDER BY v.version DESC")
                .param("id", id, Types.OTHER)
                .query(row -> {
                    versions.computeIfAbsent(row.getObject("lesson_id", UUID.class), key -> new ArrayList<>())
                            .add(new VersionSummary(row.getObject("id", UUID.class), row.getInt("version"),
                                    VersionStatus.valueOf(row.getString("status")),
                                    row.getObject("updated_at", OffsetDateTime.class).toInstant()));
                });
        Map<UUID, List<UUID>> prerequisites = jdbc.sql("SELECT r.lesson_id, r.prerequisite_lesson_id" + from
                        + "JOIN lesson_prerequisites r ON r.lesson_id = l.id" + where
                        + "ORDER BY r.prerequisite_lesson_id")
                .param("id", id, Types.OTHER)
                .query(PrerequisiteRow.class).list().stream()
                .collect(Collectors.groupingBy(PrerequisiteRow::lessonId,
                        Collectors.mapping(PrerequisiteRow::prerequisiteLessonId, Collectors.toList())));
        Map<UUID, List<AdminLesson>> lessons = new HashMap<>();
        jdbc.sql("""
                        SELECT l.id, l.unit_id, l.archived_at IS NOT NULL AS archived,
                          (SELECT v.title FROM lesson_versions v WHERE v.lesson_id = l.id
                           ORDER BY v.version DESC LIMIT 1) AS title""" + from + where + "ORDER BY l.position")
                .param("id", id, Types.OTHER)
                .query(LessonRow.class).list()
                .forEach(lesson -> lessons.computeIfAbsent(lesson.unitId(), key -> new ArrayList<>())
                        .add(new AdminLesson(lesson.id(), lesson.title(), lesson.archived(),
                                prerequisites.getOrDefault(lesson.id(), List.of()),
                                versions.getOrDefault(lesson.id(), List.of()))));
        return lessons;
    }
}
