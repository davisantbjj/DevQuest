package br.com.devquest.content;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    public record StudyLesson(UUID lessonId, int version, String pathSlug, String pathTitle, String title,
            String objective, int estimatedMinutes, int xpReward, List<ContentBlock> content,
            List<Reference> references, List<StudyQuestion> questions) {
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
                        SELECT v.*, p.slug, p.title AS path_title
                        FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id JOIN learning_paths p ON p.id = m.path_id
                        WHERE v.id = :id AND v.published_at IS NOT NULL""")
                .param("id", versionId)
                .query((row, number) -> new StudyLesson(row.getObject("lesson_id", UUID.class), row.getInt("version"),
                        row.getString("slug"), row.getString("path_title"), row.getString("title"),
                        row.getString("objective"), row.getInt("estimated_minutes"), row.getInt("xp_reward"),
                        json.readValue(row.getString("content"), LessonVersions.BLOCKS),
                        json.readValue(row.getString("source_references"), LessonVersions.REFERENCES), all))
                .single();
    }

    public List<StudyQuestion> questions(UUID versionId) {
        return questions.stored(versionId);
    }
}
