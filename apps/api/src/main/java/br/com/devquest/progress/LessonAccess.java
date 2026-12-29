package br.com.devquest.progress;

import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.LessonState;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.progress.StudentPaths.StudentPath;
import br.com.devquest.shared.error.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Decide se o aluno pode abrir uma lição e registra que ele abriu. */
@Service
public class LessonAccess {

    private final Catalog catalog;
    private final StudentPaths paths;
    private final StudentJourneys journeys;
    private final LessonRecords records;

    LessonAccess(Catalog catalog, StudentPaths paths, StudentJourneys journeys, LessonRecords records) {
        this.catalog = catalog;
        this.paths = paths;
        this.journeys = journeys;
        this.records = records;
    }

    /**
     * A trilha como o aluno a vê. Uma trilha da jornada ativa começa sozinha; as outras, só quando ele pede.
     *
     * @throws ApiException NOT_ENROLLED se ele não começou a trilha
     */
    @Transactional
    public StudentPath enter(UUID user, UUID pathId) {
        PathSummary summary = catalog.paths(List.of(pathId)).stream().findFirst()
                .orElseThrow(ApiException::notFound);
        StudentPath path = paths.of(user, List.of(summary)).getFirst();
        if (path.path().enrollment() == null) {
            if (!journeys.includes(user, pathId)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_ENROLLED",
                        "Comece a trilha antes de abrir uma lição dela.");
            }
            paths.insert(user, pathId);
        }
        return path;
    }

    @Transactional
    public void open(UUID user, UUID pathId, UUID lessonId) {
        boolean open = enter(user, pathId).lessons().stream()
                .anyMatch(node -> node.id().equals(lessonId) && node.state() != LessonState.LOCKED);
        if (!open) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "LESSON_LOCKED",
                    "Esta lição ainda está bloqueada. Conclua antes as que ela exige.");
        }
        records.opened(user, lessonId);
    }
}
