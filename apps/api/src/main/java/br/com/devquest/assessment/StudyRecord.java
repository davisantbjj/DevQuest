package br.com.devquest.assessment;

import br.com.devquest.gamification.StudyTotals;
import br.com.devquest.progress.LessonRecords;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Mede o que o aluno já estudou. */
@Service
class StudyRecord implements StudyTotals {

    private final JdbcClient jdbc;
    private final LessonRecords records;
    private final ReviewItems reviews;

    StudyRecord(JdbcClient jdbc, LessonRecords records, ReviewItems reviews) {
        this.jdbc = jdbc;
        this.records = records;
        this.reviews = reviews;
    }

    @Override
    public Totals of(UUID user) {
        return new Totals(records.completedLessons(user), perfectLessons(user), records.completedPaths(user),
                (int) skills(user).stream().filter(SkillProgress::mastered).count());
    }

    @Override
    public int reviewsDue(UUID user, LocalDate today) {
        return reviews.due(user, today).size();
    }

    /** A mesma regra do bônus de XP: só a primeira passagem conta, e uma lição sem questões não mostra acerto. */
    private int perfectLessons(UUID user) {
        return count(user, """
                SELECT count(*) FROM (
                  SELECT DISTINCT ON (lesson_id) lesson_version_id, score FROM lesson_sessions
                  WHERE user_id = :user AND completed_at IS NOT NULL ORDER BY lesson_id, completed_at
                ) first
                WHERE score = 100
                  AND EXISTS (SELECT 1 FROM questions q WHERE q.lesson_version_id = first.lesson_version_id)""");
    }

    /**
     * @param firstTryPercent arredondado para baixo
     * @param mastered 80% de acerto na primeira tentativa, em pelo menos 10 questões diferentes
     */
    record SkillProgress(String code, String name, int questionsAnswered, int firstTryPercent, boolean mastered) {
    }

    /**
     * O desempenho em cada habilidade já praticada nas lições, em ordem alfabética. De cada questão vale a passagem mais
     * recente, para que refazer a lição permita recuperar uma habilidade.
     */
    List<SkillProgress> skills(UUID user) {
        return jdbc.sql("""
                        SELECT s.code, s.name, count(*) AS answered, count(*) FILTER (WHERE is_correct) AS correct
                        FROM (
                          SELECT DISTINCT ON (q.question_key) q.id, a.is_correct
                          FROM lesson_sessions l
                          JOIN question_attempts a ON a.session_id = l.id AND a.attempt_number = 1
                          JOIN questions q ON q.id = a.question_id
                          WHERE l.user_id = :user ORDER BY q.question_key, a.attempted_at DESC
                        ) latest
                        JOIN question_skills k ON k.question_id = latest.id JOIN skills s ON s.id = k.skill_id
                        GROUP BY s.id ORDER BY s.name, s.code""")
                .param("user", user)
                .query((row, number) -> {
                    int answered = row.getInt("answered");
                    int percent = row.getInt("correct") * 100 / answered;
                    return new SkillProgress(row.getString("code"), row.getString("name"), answered, percent,
                            answered >= 10 && percent >= 80);
                })
                .list();
    }

    private int count(UUID user, String sql) {
        return jdbc.sql(sql).param("user", user).query(Integer.class).single();
    }
}
