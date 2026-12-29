package br.com.devquest.content;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Os módulos que têm lições no ar, e as questões deles, para o nivelamento e o teste do módulo. */
@Repository
public class StudyModules {

    private final JdbcClient jdbc;

    StudyModules(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param lessons as que estão no ar, em ordem
     * @param questions quantas questões elas têm, somadas
     */
    public record StudyModule(UUID pathId, UUID id, String title, List<UUID> lessons, int questions) {
    }

    private record Row(UUID pathId, UUID id, String title, UUID lessonId, int questions) {
    }

    /** Os módulos de cada trilha visível, em ordem. A trilha sem lições no ar fica de fora. */
    public Map<UUID, List<StudyModule>> of(Collection<UUID> pathIds) {
        return pathIds.isEmpty() ? Map.of() : read("m.path_id IN (:ids)", pathIds).stream()
                .collect(Collectors.groupingBy(StudyModule::pathId));
    }

    /** Vazio se o módulo não tem lição no ar. */
    public Optional<StudyModule> find(UUID id) {
        return read("m.id IN (:ids)", List.of(id)).stream().findFirst();
    }

    /**
     * Sorteia questões do módulo. Passa por todas as lições antes de repetir uma.
     *
     * @param except questões que o aluno já viu, em qualquer versão
     */
    public List<UUID> draw(UUID module, Collection<UUID> except, int limit) {
        String unseen = except.isEmpty() ? ""
                : " AND q.question_key NOT IN (SELECT question_key FROM questions WHERE id IN (:except))";
        JdbcClient.StatementSpec sql = jdbc.sql("""
                        SELECT id FROM (
                          SELECT q.id, row_number() OVER (PARTITION BY l.id ORDER BY random()) AS turn
                          FROM lessons l %s JOIN questions q ON q.lesson_version_id = v.id
                          WHERE m.id = :module%s
                        ) drawn ORDER BY turn, random() LIMIT :limit""".formatted(Catalog.LESSON_ON_AIR, unseen))
                .param("module", module)
                .param("limit", limit);
        return (except.isEmpty() ? sql : sql.param("except", except)).query(UUID.class).list();
    }

    /** A lição de cada questão. */
    public Map<UUID, UUID> lessonsOf(Collection<UUID> questions) {
        Map<UUID, UUID> result = new HashMap<>();
        if (!questions.isEmpty()) {
            jdbc.sql("""
                            SELECT q.id, v.lesson_id FROM questions q
                            JOIN lesson_versions v ON v.id = q.lesson_version_id WHERE q.id IN (:ids)""")
                    .param("ids", questions)
                    .query(row -> {
                        result.put(row.getObject("id", UUID.class), row.getObject("lesson_id", UUID.class));
                    });
        }
        return result;
    }

    private List<StudyModule> read(String filter, Collection<UUID> ids) {
        Map<UUID, List<Row>> modules = jdbc.sql("""
                        SELECT m.path_id, m.id, m.title, l.id AS lesson_id,
                          (SELECT count(*) FROM questions q WHERE q.lesson_version_id = v.id) AS questions
                        FROM lessons l %s WHERE %s
                        ORDER BY m.path_id, m.position, u.position, l.position"""
                        .formatted(Catalog.LESSON_ON_AIR, filter))
                .param("ids", ids)
                .query(Row.class).list().stream()
                .collect(Collectors.groupingBy(Row::id, LinkedHashMap::new, Collectors.toList()));
        return modules.values().stream()
                .map(rows -> new StudyModule(rows.getFirst().pathId(), rows.getFirst().id(), rows.getFirst().title(),
                        rows.stream().map(Row::lessonId).toList(), rows.stream().mapToInt(Row::questions).sum()))
                .toList();
    }
}
