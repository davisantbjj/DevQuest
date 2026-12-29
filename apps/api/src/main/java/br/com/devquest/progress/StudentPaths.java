package br.com.devquest.progress;

import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.EnrollmentState;
import br.com.devquest.content.Catalog.EnrollmentStatus;
import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.LessonState;
import br.com.devquest.content.Catalog.PathLesson;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.shared.error.ApiException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** As trilhas com o progresso de um aluno. */
@Service
public class StudentPaths {

    private final JdbcClient jdbc;
    private final Catalog catalog;

    StudentPaths(JdbcClient jdbc, Catalog catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    /**
     * @param path com a matrícula, se houver
     * @param finished não falta nada para estudar
     * @param nextLesson null se não falta nenhuma
     */
    public record StudentPath(PathSummary path, List<LessonNode> lessons, boolean finished, LessonNode nextLesson) {

        int completedLessons() {
            return count(LessonState.COMPLETED);
        }

        int skippedLessons() {
            return count(LessonState.SKIPPED);
        }

        private int count(LessonState state) {
            return (int) lessons.stream().filter(node -> node.state() == state).count();
        }
    }

    public record Enrollment(PathSummary path, Instant startedAt, Instant completedAt, LessonNode nextLesson) {
    }

    private record Enrolled(EnrollmentStatus status, Instant startedAt, Instant completedAt) {
    }

    /** Na mesma ordem em que as trilhas foram recebidas. */
    public List<StudentPath> of(UUID user, List<PathSummary> paths) {
        Map<UUID, Enrolled> enrolled = enrolled(user);
        Map<UUID, LessonProgress> progress = progress(user);
        Map<UUID, List<PathLesson>> lessons = catalog.lessons(paths.stream().map(PathSummary::id).toList()).stream()
                .collect(Collectors.groupingBy(PathLesson::pathId));
        return paths.stream().map(path -> {
            List<LessonNode> nodes = LessonMap.of(lessons.getOrDefault(path.id(), List.of()), progress);
            Enrolled own = enrolled.get(path.id());
            LessonNode next = LessonMap.next(nodes);
            // Quem concluiu a trilha continua com ela concluída quando entra uma lição nova.
            boolean finished = own != null
                    && (own.status() == EnrollmentStatus.COMPLETED || !nodes.isEmpty() && next == null);
            StudentPath result = new StudentPath(path, nodes, finished, next);
            return own == null ? result : new StudentPath(path.with(new EnrollmentState(
                    finished ? EnrollmentStatus.COMPLETED : EnrollmentStatus.ACTIVE, result.completedLessons(),
                    result.skippedLessons(),
                    percent(result.completedLessons() + result.skippedLessons(), nodes.size()))), nodes, finished, next);
        }).toList();
    }

    /** A começada por último vem primeiro. Uma trilha fora do ar some daqui, e o progresso continua guardado. */
    public List<Enrollment> enrollments(UUID user) {
        Map<UUID, Enrolled> enrolled = enrolled(user);
        Map<UUID, StudentPath> paths = of(user, catalog.paths(enrolled.keySet())).stream()
                .collect(Collectors.toMap(path -> path.path().id(), path -> path));
        return enrolled.keySet().stream().filter(paths::containsKey)
                .map(id -> describe(paths.get(id), enrolled.get(id)))
                .toList();
    }

    @Transactional
    public Enrollment enroll(UUID user, UUID pathId) {
        List<PathSummary> path = catalog.paths(List.of(pathId));
        if (path.isEmpty()) {
            throw ApiException.notFound();
        }
        insert(user, pathId);
        return describe(of(user, path).getFirst(), enrolled(user).get(pathId));
    }

    void insert(UUID user, UUID pathId) {
        jdbc.sql("INSERT INTO path_enrollments (user_id, path_id) VALUES (:user, :path) ON CONFLICT DO NOTHING")
                .param("user", user)
                .param("path", pathId)
                .update();
    }

    static int percent(int part, int total) {
        return total == 0 ? 0 : part * 100 / total;
    }

    private static Enrollment describe(StudentPath path, Enrolled enrolled) {
        return new Enrollment(path.path(), enrolled.startedAt(), enrolled.completedAt(), path.nextLesson());
    }

    private Map<UUID, Enrolled> enrolled(UUID user) {
        Map<UUID, Enrolled> result = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT path_id, status, started_at, completed_at FROM path_enrollments
                        WHERE user_id = :user ORDER BY started_at DESC, path_id""")
                .param("user", user)
                .query(row -> {
                    OffsetDateTime completed = row.getObject("completed_at", OffsetDateTime.class);
                    result.put(row.getObject("path_id", UUID.class),
                            new Enrolled(EnrollmentStatus.valueOf(row.getString("status")),
                                    row.getObject("started_at", OffsetDateTime.class).toInstant(),
                                    completed == null ? null : completed.toInstant()));
                });
        return result;
    }

    private Map<UUID, LessonProgress> progress(UUID user) {
        Map<UUID, LessonProgress> result = new HashMap<>();
        jdbc.sql("SELECT lesson_id, status, best_score FROM lesson_progress WHERE user_id = :user")
                .param("user", user)
                .query(row -> {
                    result.put(row.getObject("lesson_id", UUID.class), new LessonProgress(
                            LessonState.valueOf(row.getString("status")), row.getObject("best_score", Integer.class)));
                });
        return result;
    }
}
