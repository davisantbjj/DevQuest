package br.com.devquest.progress;

import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.progress.StudentPaths.StudentPath;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** O resumo de cada lição do aluno (lesson_progress) e a conclusão da trilha. */
@Service
public class LessonRecords {

    private final JdbcClient jdbc;
    private final Catalog catalog;
    private final StudentPaths paths;

    LessonRecords(JdbcClient jdbc, Catalog catalog, StudentPaths paths) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.paths = paths;
    }

    /**
     * @param first a primeira vez que o aluno conclui a lição
     * @param pathCompleted a trilha terminou com esta conclusão
     * @param next null se não falta nenhuma, ou se a trilha saiu do ar
     */
    public record Outcome(boolean first, boolean pathCompleted, LessonNode next) {
    }

    /** Abrir de novo uma lição concluída não desfaz a conclusão. */
    void opened(UUID user, UUID lesson) {
        jdbc.sql("""
                        INSERT INTO lesson_progress (user_id, lesson_id, status) VALUES (:user, :lesson, 'IN_PROGRESS')
                        ON CONFLICT (user_id, lesson_id) DO UPDATE SET last_activity_at = excluded.last_activity_at""")
                .param("user", user)
                .param("lesson", lesson)
                .update();
    }

    /** Faz parte da transação que conclui a passagem. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void completed(UUID user, UUID path, UUID lesson, int score, Instant at) {
        jdbc.sql("""
                        INSERT INTO lesson_progress AS p
                          (user_id, lesson_id, status, best_score, first_completed_at, last_activity_at)
                        VALUES (:user, :lesson, 'COMPLETED', :score, :at, :at)
                        ON CONFLICT (user_id, lesson_id) DO UPDATE SET status = 'COMPLETED',
                          best_score = greatest(p.best_score, excluded.best_score),
                          first_completed_at = coalesce(p.first_completed_at, excluded.first_completed_at),
                          last_activity_at = excluded.last_activity_at""")
                .param("user", user)
                .param("lesson", lesson)
                .param("score", score)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
        // Segura a matrícula: se as duas últimas lições forem concluídas juntas, a segunda enxerga a primeira.
        jdbc.sql("SELECT status FROM path_enrollments WHERE user_id = :user AND path_id = :path FOR UPDATE")
                .param("user", user)
                .param("path", path)
                .query(String.class).optional();
        if (studentPath(user, path).filter(StudentPath::finished).isPresent()) {
            jdbc.sql("""
                            UPDATE path_enrollments SET status = 'COMPLETED', completed_at = :at
                            WHERE user_id = :user AND path_id = :path AND status = 'ACTIVE'""")
                    .param("user", user)
                    .param("path", path)
                    .param("at", at.atOffset(ZoneOffset.UTC))
                    .update();
        }
    }

    /**
     * Vale também para uma conclusão antiga, repetida pelo navegador.
     *
     * @param at a hora exata gravada na conclusão; é ela que diz o que aconteceu junto
     */
    public Outcome outcome(UUID user, UUID path, UUID lesson, Instant at) {
        boolean first = jdbc.sql("""
                        SELECT count(*) > 0 FROM lesson_progress
                        WHERE user_id = :user AND lesson_id = :lesson AND first_completed_at = :at""")
                .param("user", user)
                .param("lesson", lesson)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(Boolean.class).single();
        boolean pathCompleted = jdbc.sql("""
                        SELECT count(*) > 0 FROM path_enrollments
                        WHERE user_id = :user AND path_id = :path AND completed_at = :at""")
                .param("user", user)
                .param("path", path)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(Boolean.class).single();
        return new Outcome(first, pathCompleted, studentPath(user, path).map(StudentPath::nextLesson).orElse(null));
    }

    public int completedLessons(UUID user) {
        return jdbc.sql("SELECT count(*) FROM lesson_progress WHERE user_id = :user AND status = 'COMPLETED'")
                .param("user", user)
                .query(Integer.class).single();
    }

    public int completedPaths(UUID user) {
        return jdbc.sql("SELECT count(*) FROM path_enrollments WHERE user_id = :user AND status = 'COMPLETED'")
                .param("user", user)
                .query(Integer.class).single();
    }

    private Optional<StudentPath> studentPath(UUID user, UUID path) {
        List<PathSummary> onAir = catalog.paths(List.of(path));
        return paths.of(user, onAir).stream().findFirst();
    }
}
