package br.com.devquest.progress;

import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.JourneyDetail;
import br.com.devquest.content.Catalog.PathDetail;
import br.com.devquest.content.Catalog.PathPage;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.content.Catalog.Prerequisite;
import br.com.devquest.content.Level;
import br.com.devquest.progress.StudentJourneys.MyJourney;
import br.com.devquest.progress.StudentPaths.Enrollment;
import br.com.devquest.progress.StudentPaths.StudentPath;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Trilhas e jornadas. As de leitura são públicas; para quem entrou, vêm com o progresso (user não é null). */
@RestController
@RequestMapping("/api/v1")
class StudyMapController {

    private final Catalog catalog;
    private final StudentPaths paths;
    private final StudentJourneys journeys;

    StudyMapController(Catalog catalog, StudentPaths paths, StudentJourneys journeys) {
        this.catalog = catalog;
        this.paths = paths;
        this.journeys = journeys;
    }

    record ChooseJourneyRequest(@NotNull(message = "Escolha uma jornada.") UUID journeyId) {
    }

    @GetMapping("/learning-paths")
    PathPage paths(@RequestParam(required = false) UUID areaId,
            @RequestParam(required = false) Level difficulty,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication user) {
        PathPage found = catalog.paths(areaId, difficulty, q, page, size);
        return new PathPage(withProgress(found.items(), user), found.page());
    }

    @GetMapping("/learning-paths/{slug}")
    PathDetail path(@PathVariable String slug, Authentication user) {
        PathDetail detail = catalog.path(slug).orElseThrow(ApiException::notFound);
        if (user == null) {
            return detail;
        }
        StudentPath own = paths.of(id(user), List.of(detail.path())).getFirst();
        List<UUID> needed = detail.prerequisites().stream().map(Prerequisite::id).toList();
        Map<UUID, Boolean> met = paths.of(id(user), catalog.paths(needed)).stream()
                .collect(Collectors.toMap(path -> path.path().id(), StudentPath::finished));
        return detail.with(own.path(), detail.prerequisites().stream()
                .map(path -> new Prerequisite(path.id(), path.title(), met.getOrDefault(path.id(), false)))
                .toList(), own.lessons());
    }

    @GetMapping("/journeys/{slug}")
    JourneyDetail journey(@PathVariable String slug, Authentication user) {
        JourneyDetail detail = catalog.journey(slug).orElseThrow(ApiException::notFound);
        return new JourneyDetail(detail.journey(), withProgress(detail.paths(), user));
    }

    @GetMapping("/me/enrollments")
    List<Enrollment> enrollments(Authentication user) {
        return paths.enrollments(id(user));
    }

    @PutMapping("/me/enrollments/{pathId}")
    Enrollment enroll(@PathVariable UUID pathId, Authentication user) {
        return paths.enroll(id(user), pathId);
    }

    @GetMapping("/me/journey")
    MyJourney myJourney(Authentication user) {
        return journeys.of(id(user)).orElseThrow(StudentJourneys::noActiveJourney);
    }

    @PutMapping("/me/journey")
    MyJourney chooseJourney(@Valid @RequestBody ChooseJourneyRequest body, Authentication user) {
        return journeys.choose(id(user), body.journeyId());
    }

    @DeleteMapping("/me/journey")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leaveJourney(Authentication user) {
        journeys.leave(id(user));
    }

    private List<PathSummary> withProgress(List<PathSummary> found, Authentication user) {
        return user == null ? found : paths.of(id(user), found).stream().map(StudentPath::path).toList();
    }

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
