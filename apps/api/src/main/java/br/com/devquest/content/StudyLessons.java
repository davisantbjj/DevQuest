package br.com.devquest.content;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** As lições para quem estuda. */
@Repository
public class StudyLessons {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Questions questions;

    StudyLessons(JdbcClient jdbc, JsonMapper json, Questions questions) {
        this.jdbc = jdbc;
        this.json = json;
        this.questions = questions;
    }

    /** Onde a lição está e a versão que vale para quem a abre agora. */
    public record OnAir(UUID pathId, UUID versionId) {
    }

    public record StudyLesson(UUID lessonId, UUID pathId, int version, String pathSlug, String pathTitle, String title,
            String objective, int estimatedMinutes, int xpReward, List<ContentBlock> content,
            List<Reference> references, List<StudyQuestion> questions) {
    }

    public record Titles(UUID versionId, String lesson, String path) {
    }

    /** Vazio se a lição, a trilha ou a área não estiver publicada. */
    public Optional<OnAir> onAir(UUID lessonId) {
        return jdbc.sql("SELECT m.path_id, v.id AS version_id FROM lessons l " + Catalog.LESSON_ON_AIR
                        + " WHERE l.id = :id")
                .param("id", lessonId)
                .query(OnAir.class).optional();
    }

    /** Qualquer versão que já foi ao ar: quem começou em uma termina nela, mesmo que outra entre no lugar. */
    public StudyLesson version(UUID versionId) {
        List<StudyQuestion> all = questions(versionId);
        return jdbc.sql("""
                        SELECT v.*, p.id AS path_id, p.slug, p.title AS path_title
                        FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id JOIN learning_paths p ON p.id = m.path_id
                        WHERE v.id = :id AND v.published_at IS NOT NULL""")
                .param("id", versionId)
                .query((row, number) -> new StudyLesson(row.getObject("lesson_id", UUID.class),
                        row.getObject("path_id", UUID.class), row.getInt("version"), row.getString("slug"),
                        row.getString("path_title"), row.getString("title"),
                        row.getString("objective"), row.getInt("estimated_minutes"), row.getInt("xp_reward"),
                        json.readValue(row.getString("content"), LessonVersions.BLOCKS),
                        json.readValue(row.getString("source_references"), LessonVersions.REFERENCES), all))
                .single();
    }

    /** O nome da lição em cada versão e o da trilha dela, inclusive do que já saiu do ar. */
    public Map<UUID, Titles> titles(Collection<UUID> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                        SELECT v.id AS version_id, v.title AS lesson, p.title AS path
                        FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id JOIN learning_paths p ON p.id = m.path_id
                        WHERE v.id IN (:ids)""")
                .param("ids", versionIds)
                .query(Titles.class).list().stream()
                .collect(Collectors.toMap(Titles::versionId, Function.identity()));
    }

    public List<StudyQuestion> questions(UUID versionId) {
        return questions.stored(versionId);
    }

    /** Em qualquer versão que já foi ao ar. */
    public Optional<StudyQuestion> question(UUID id) {
        return questions.published(id);
    }

    /**
     * A questão que vale hoje para cada código. Fica de fora a que saiu da lição e a de uma lição, trilha ou área que
     * saiu do ar.
     */
    public Map<UUID, UUID> questionsOnAir(Collection<UUID> keys) {
        Map<UUID, UUID> result = new HashMap<>();
        if (!keys.isEmpty()) {
            jdbc.sql("SELECT q.question_key, q.id FROM lessons l " + Catalog.LESSON_ON_AIR
                            + " JOIN questions q ON q.lesson_version_id = v.id WHERE q.question_key IN (:keys)")
                    .param("keys", keys)
                    .query(row -> {
                        result.put(row.getObject("question_key", UUID.class), row.getObject("id", UUID.class));
                    });
        }
        return result;
    }
}
