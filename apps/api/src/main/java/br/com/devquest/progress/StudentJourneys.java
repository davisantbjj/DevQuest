package br.com.devquest.progress;

import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.JourneyDetail;
import br.com.devquest.content.Catalog.JourneySummary;
import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.progress.StudentPaths.StudentPath;
import br.com.devquest.shared.error.ApiException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A jornada que o aluno segue, no máximo uma. O progresso dela é o das trilhas; sair não apaga nada. */
@Service
public class StudentJourneys {

    private final JdbcClient jdbc;
    private final Catalog catalog;
    private final StudentPaths paths;

    StudentJourneys(JdbcClient jdbc, Catalog catalog, StudentPaths paths) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.paths = paths;
    }

    public record MyJourney(JourneySummary journey, int progressPercent, int completedPaths, PathSummary currentPath,
            LessonNode nextLesson, Instant startedAt) {
    }

    private record Chosen(UUID journeyId, OffsetDateTime startedAt) {
    }

    /** Vazio também se a jornada saiu do ar. */
    public Optional<MyJourney> of(UUID user) {
        return chosen(user).flatMap(chosen -> catalog.journey(chosen.journeyId())
                .map(journey -> describe(journey, user, chosen.startedAt().toInstant())));
    }

    @Transactional
    public MyJourney choose(UUID user, UUID journeyId) {
        if (catalog.journey(journeyId).isEmpty()) {
            throw ApiException.notFound();
        }
        // Escolher de novo a mesma não muda a data de início.
        jdbc.sql("""
                        INSERT INTO student_journeys AS s (user_id, journey_id) VALUES (:user, :journey)
                        ON CONFLICT (user_id) DO UPDATE SET journey_id = excluded.journey_id, started_at = now()
                        WHERE s.journey_id <> excluded.journey_id""")
                .param("user", user)
                .param("journey", journeyId)
                .update();
        PathSummary current = of(user).orElseThrow(StudentJourneys::noActiveJourney).currentPath();
        if (current != null) {
            paths.insert(user, current.id());
        }
        return of(user).orElseThrow(StudentJourneys::noActiveJourney);
    }

    public void leave(UUID user) {
        jdbc.sql("DELETE FROM student_journeys WHERE user_id = :user").param("user", user).update();
    }

    boolean includes(UUID user, UUID pathId) {
        return chosen(user).flatMap(chosen -> catalog.journey(chosen.journeyId())).stream()
                .flatMap(journey -> journey.paths().stream()).anyMatch(path -> path.id().equals(pathId));
    }

    static ApiException noActiveJourney() {
        return new ApiException(HttpStatus.NOT_FOUND, "NO_ACTIVE_JOURNEY", "Você não está seguindo uma jornada.");
    }

    private MyJourney describe(JourneyDetail journey, UUID user, Instant startedAt) {
        List<StudentPath> all = paths.of(user, journey.paths());
        // Uma trilha que ficou sem lições no ar não prende ninguém.
        Optional<StudentPath> current = all.stream()
                .filter(path -> !path.finished() && !path.lessons().isEmpty()).findFirst();
        int lessons = all.stream().mapToInt(path -> path.lessons().size()).sum();
        int done = all.stream().mapToInt(path -> path.completedLessons() + path.skippedLessons()).sum();
        return new MyJourney(journey.journey(), StudentPaths.percent(done, lessons),
                (int) all.stream().filter(StudentPath::finished).count(),
                current.map(StudentPath::path).orElse(null), current.map(StudentPath::nextLesson).orElse(null),
                startedAt);
    }

    private Optional<Chosen> chosen(UUID user) {
        return jdbc.sql("SELECT journey_id, started_at FROM student_journeys WHERE user_id = :user")
                .param("user", user)
                .query(Chosen.class).optional();
    }
}
