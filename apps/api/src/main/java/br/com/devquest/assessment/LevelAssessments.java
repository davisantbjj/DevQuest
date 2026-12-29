package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonSessions.StudentQuestion;
import br.com.devquest.assessment.LevelSearch.Candidate;
import br.com.devquest.assessment.LevelSearch.Given;
import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.JourneySummary;
import br.com.devquest.content.Catalog.PathSummary;
import br.com.devquest.content.Level;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.StudyLessons;
import br.com.devquest.content.StudyModules;
import br.com.devquest.content.StudyModules.StudyModule;
import br.com.devquest.progress.LessonRecords;
import br.com.devquest.progress.StudentJourneys;
import br.com.devquest.progress.StudentJourneys.MyJourney;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * O nivelamento da entrada: percorre as trilhas que o aluno diz conhecer, estima o nível em cada uma e sugere onde
 * começar. Nunca diz se uma resposta estava certa, e nunca bloqueia o que já estava aberto.
 */
@Service
class LevelAssessments {

    private static final Duration COOLDOWN = Duration.ofDays(7);

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Catalog catalog;
    private final StudyLessons lessons;
    private final StudyModules modules;
    private final LessonRecords records;
    private final StudentJourneys journeys;

    LevelAssessments(JdbcClient jdbc, JsonMapper json, Catalog catalog, StudyLessons lessons, StudyModules modules,
            LessonRecords records, StudentJourneys journeys) {
        this.jdbc = jdbc;
        this.json = json;
        this.catalog = catalog;
        this.lessons = lessons;
        this.modules = modules;
        this.records = records;
        this.journeys = journeys;
    }

    record AssessedPath(@NotNull(message = "Diga qual é a trilha.") UUID pathId,
            @NotNull(message = "Diga se já conhece a trilha.") Boolean hasExperience) {
    }

    record AssessmentStart(@NotEmpty(message = "Falta dizer quais trilhas você conhece.") @Size(max = 100)
            List<@NotNull @Valid AssessedPath> paths) {
    }

    /** @param answer null é "não sei" */
    record AssessmentAnswer(@NotNull(message = "Diga qual é a questão.") UUID questionId, @Valid Answer answer) {
    }

    record StartPoint(@NotNull(message = "Diga qual é a trilha.") UUID pathId,
            @NotNull(message = "Diga qual é o módulo.") UUID moduleId) {
    }

    /** @param journeyId null para estudar trilhas avulsas */
    record AssessmentAcceptance(@NotNull(message = "Faltam os pontos de partida.") @Size(max = 100)
            List<@NotNull @Valid StartPoint> startPoints, UUID journeyId) {
    }

    /**
     * @param nextQuestion null quando terminou
     * @param result null enquanto não terminou
     */
    record AssessmentState(UUID id, int answered, int maxQuestions, StudentQuestion nextQuestion,
            AssessmentResult result) {
    }

    record AssessmentResult(Level overallLevel, List<PathLevel> paths, JourneySummary suggestedJourney,
            Instant finishedAt, Instant acceptedAt, Instant retryAvailableAt) {
    }

    /**
     * @param suggestedModule null quando não há onde começar: o aluno domina tudo, ou a trilha não tem lições no ar
     * @param startOptions o módulo sugerido e os anteriores, em ordem; todos, para quem domina a trilha
     */
    record PathLevel(UUID pathId, String title, Level level, int masteredModules, int totalModules,
            ModuleRef suggestedModule, List<ModuleRef> startOptions) {
    }

    record ModuleRef(UUID id, String title) {
    }

    record AcceptanceResult(int skippedLessons, MyJourney journey) {
    }

    /** @param created falso quando já havia um aberto */
    record Opened(AssessmentState state, boolean created) {
    }

    private record Assessment(UUID id, Instant finishedAt, Level overallLevel, Instant acceptedAt) {
    }

    /** O resultado (level em diante) é null enquanto não terminou. */
    private record PathRow(UUID pathId, boolean hasExperience, Level level, Integer masteredModules,
            Integer totalModules, UUID suggestedModuleId) {
    }

    /** @param correct null enquanto espera a resposta */
    private record Asked(UUID pathId, UUID moduleId, UUID questionId, Boolean correct) {
    }

    /** Se já houver um aberto, continua nele, e as trilhas recebidas não contam. */
    @Transactional
    public Opened start(UUID user, AssessmentStart request) {
        Optional<Assessment> latest = latest(user);
        if (latest.isPresent() && latest.get().finishedAt() == null) {
            return new Opened(state(user, latest.get()), false);
        }
        if (latest.filter(last -> Instant.now().isBefore(retryAt(last))).isPresent()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ASSESSMENT_COOLDOWN",
                    "Você fez o nivelamento há menos de 7 dias. Para avançar em uma trilha, use o teste do módulo.");
        }
        requireVisible(request.paths());
        requireQuestions(request.paths());
        // O índice one_open_assessment impede um segundo aberto, se dois pedidos chegarem juntos.
        Optional<UUID> created = jdbc.sql("""
                        INSERT INTO level_assessments (user_id) VALUES (:user)
                        ON CONFLICT (user_id) WHERE finished_at IS NULL DO NOTHING RETURNING id""")
                .param("user", user)
                .query(UUID.class).optional();
        created.ifPresent(id -> {
            for (int i = 0; i < request.paths().size(); i++) {
                jdbc.sql("""
                                INSERT INTO level_assessment_paths (assessment_id, path_id, position, has_experience)
                                VALUES (:id, :path, :position, :experience)""")
                        .param("id", id)
                        .param("path", request.paths().get(i).pathId())
                        .param("position", i + 1)
                        .param("experience", request.paths().get(i).hasExperience())
                        .update();
            }
            advance(id);
        });
        return new Opened(state(user, latest(user).orElseThrow()), created.isPresent());
    }

    @Transactional(readOnly = true)
    public AssessmentState latestState(UUID user) {
        return state(user, latest(user).orElseThrow(ApiException::notFound));
    }

    @Transactional(readOnly = true)
    public AssessmentState get(UUID user, UUID id) {
        return state(user, find(user, id, ""));
    }

    @Transactional
    public AssessmentState answer(UUID user, UUID id, AssessmentAnswer request) {
        Assessment assessment = find(user, id, " FOR UPDATE");
        List<Asked> asked = asked(id);
        Optional<Asked> pending = asked.stream().filter(one -> one.correct() == null).findFirst();
        if (pending.isEmpty() || !pending.get().questionId().equals(request.questionId())) {
            // O navegador pode repetir o envio da última resposta se a internet falhar na volta.
            boolean repeated = asked.stream().filter(one -> one.correct() != null).reduce((first, last) -> last)
                    .filter(last -> last.questionId().equals(request.questionId())).isPresent();
            if (repeated) {
                return state(user, assessment);
            }
            throw assessment.finishedAt() != null
                    ? new ApiException(HttpStatus.CONFLICT, "ASSESSMENT_FINISHED", "Este nivelamento já terminou.")
                    : new ApiException(HttpStatus.CONFLICT, "NOT_CURRENT_QUESTION",
                            "Esta não é a pergunta atual. Recarregue a página.");
        }
        Answer answer = request.answer();
        boolean correct = answer != null && lessons.question(request.questionId()).orElseThrow().accepts(answer);
        jdbc.sql("""
                        UPDATE level_assessment_answers
                        SET answer = CAST(:answer AS jsonb), is_correct = :correct, answered_at = now()
                        WHERE assessment_id = :id AND question_id = :question""")
                .param("answer", answer == null ? null : json.writeValueAsString(answer), Types.VARCHAR)
                .param("correct", correct)
                .param("id", id)
                .param("question", request.questionId())
                .update();
        advance(id);
        return get(user, id);
    }

    /** Encerra com o que já foi respondido. Repetir só lê o resultado. */
    @Transactional
    public AssessmentState finish(UUID user, UUID id) {
        if (find(user, id, " FOR UPDATE").finishedAt() == null) {
            close(id);
        }
        return get(user, id);
    }

    /**
     * Matricula o aluno nas trilhas que ele já conhecia e dispensa as lições antes do ponto de partida. As outras
     * trilhas começam quando ele quiser, ou pela jornada.
     */
    @Transactional
    public AcceptanceResult accept(UUID user, UUID id, AssessmentAcceptance request) {
        Assessment assessment = find(user, id, " FOR UPDATE");
        if (assessment.finishedAt() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "ASSESSMENT_NOT_FINISHED", "Termine o nivelamento antes.");
        }
        if (assessment.acceptedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_ACCEPTED",
                    "Você já confirmou o ponto de partida deste nivelamento.");
        }
        Map<UUID, UUID> earlier = new HashMap<>();
        request.startPoints().forEach(point -> earlier.put(point.pathId(), point.moduleId()));
        List<PathRow> rows = paths(id);
        if (!rows.stream().map(PathRow::pathId).collect(Collectors.toSet()).containsAll(earlier.keySet())) {
            throw invalidStart();
        }
        Map<UUID, List<StudyModule>> onAir = modules.of(rows.stream().map(PathRow::pathId).toList());
        Instant at = jdbc.sql("UPDATE level_assessments SET accepted_at = now() WHERE id = :id RETURNING accepted_at")
                .param("id", id)
                .query(OffsetDateTime.class).single().toInstant();
        int skipped = 0;
        for (PathRow row : rows.stream().sorted(Comparator.comparing(PathRow::pathId)).toList()) {
            List<StudyModule> all = onAir.getOrDefault(row.pathId(), List.of());
            int start = startIndex(row, all);
            UUID chosen = earlier.get(row.pathId());
            if (chosen != null) {
                int index = all.stream().map(StudyModule::id).toList().indexOf(chosen);
                if (index < 0) {
                    throw invalidStart();
                }
                if (index > start) {
                    throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "START_AFTER_SUGGESTED",
                            "Para começar depois do ponto sugerido, faça o teste do módulo.");
                }
                start = index;
            }
            jdbc.sql("""
                            UPDATE level_assessment_paths SET chosen_module_id = :module
                            WHERE assessment_id = :id AND path_id = :path""")
                    .param("module", start < all.size() ? all.get(start).id() : null, Types.OTHER)
                    .param("id", id)
                    .param("path", row.pathId())
                    .update();
            if (row.hasExperience() && !all.isEmpty()) {
                List<UUID> known = all.subList(0, start).stream().flatMap(module -> module.lessons().stream()).toList();
                skipped += records.skip(user, row.pathId(), known, at);
            }
        }
        if (request.journeyId() == null) {
            journeys.leave(user);
            return new AcceptanceResult(skipped, null);
        }
        return new AcceptanceResult(skipped, journeys.choose(user, request.journeyId()));
    }

    /** Escolhe a próxima pergunta, uma trilha por vez, ou encerra se não falta nenhuma. */
    private void advance(UUID id) {
        List<PathRow> known = paths(id).stream().filter(PathRow::hasExperience).toList();
        List<Asked> asked = asked(id);
        List<UUID> seen = asked.stream().map(Asked::questionId).toList();
        Map<UUID, List<StudyModule>> onAir = modules.of(known.stream().map(PathRow::pathId).toList());
        for (PathRow path : known) {
            Optional<UUID> module = LevelSearch.next(candidates(onAir.get(path.pathId())), given(asked, path.pathId()));
            List<UUID> question = module.map(next -> modules.draw(next, seen, 1)).orElse(List.of());
            if (!question.isEmpty()) {
                jdbc.sql("""
                                INSERT INTO level_assessment_answers
                                  (assessment_id, path_id, question_id, module_id, position)
                                VALUES (:id, :path, :question, :module, :position)""")
                        .param("id", id)
                        .param("path", path.pathId())
                        .param("question", question.getFirst())
                        .param("module", module.get())
                        .param("position", asked.size() + 1)
                        .update();
                return;
            }
        }
        close(id);
    }

    private void close(UUID id) {
        jdbc.sql("DELETE FROM level_assessment_answers WHERE assessment_id = :id AND answered_at IS NULL")
                .param("id", id)
                .update();
        List<PathRow> rows = paths(id);
        List<Asked> asked = asked(id);
        Map<UUID, List<StudyModule>> onAir = modules.of(rows.stream().map(PathRow::pathId).toList());
        int masteredInAll = 0;
        int totalInAll = 0;
        for (PathRow row : rows) {
            List<StudyModule> all = onAir.getOrDefault(row.pathId(), List.of());
            int mastered = LevelSearch.mastered(candidates(all), given(asked, row.pathId()));
            masteredInAll += mastered;
            totalInAll += all.size();
            jdbc.sql("""
                            UPDATE level_assessment_paths SET level = :level, mastered_modules = :mastered,
                              total_modules = :total, suggested_module_id = :suggested
                            WHERE assessment_id = :id AND path_id = :path""")
                    .param("level", LevelSearch.level(mastered, all.size()).name())
                    .param("mastered", mastered)
                    .param("total", all.size())
                    .param("suggested", mastered < all.size() ? all.get(mastered).id() : null, Types.OTHER)
                    .param("id", id)
                    .param("path", row.pathId())
                    .update();
        }
        jdbc.sql("UPDATE level_assessments SET finished_at = now(), overall_level = :level WHERE id = :id")
                .param("level", LevelSearch.level(masteredInAll, totalInAll).name())
                .param("id", id)
                .update();
    }

    private AssessmentState state(UUID user, Assessment assessment) {
        List<PathRow> rows = paths(assessment.id());
        List<Asked> asked = asked(assessment.id());
        Map<UUID, List<StudyModule>> onAir = modules.of(rows.stream().map(PathRow::pathId).toList());
        int answered = (int) asked.stream().filter(one -> one.correct() != null).count();
        int max = rows.stream().filter(PathRow::hasExperience)
                .mapToInt(row -> LevelSearch.maxQuestions(candidates(onAir.get(row.pathId())))).sum();
        StudentQuestion next = asked.stream().filter(one -> one.correct() == null).findFirst()
                .map(one -> StudentQuestion.unanswered(lessons.question(one.questionId()).orElseThrow(), answered + 1,
                        assessment.id()))
                .orElse(null);
        return new AssessmentState(assessment.id(), answered, Math.max(max, asked.size()), next,
                assessment.finishedAt() == null ? null : result(user, assessment, rows, onAir));
    }

    /** Uma trilha que saiu do ar some do resultado. */
    private AssessmentResult result(UUID user, Assessment assessment, List<PathRow> rows,
            Map<UUID, List<StudyModule>> onAir) {
        Map<UUID, PathSummary> visible = catalog.paths(rows.stream().map(PathRow::pathId).toList()).stream()
                .collect(Collectors.toMap(PathSummary::id, Function.identity()));
        List<PathLevel> levels = rows.stream().filter(row -> visible.containsKey(row.pathId())).map(row -> {
            List<ModuleRef> all = onAir.getOrDefault(row.pathId(), List.of()).stream()
                    .map(module -> new ModuleRef(module.id(), module.title())).toList();
            int start = startIndex(row, onAir.getOrDefault(row.pathId(), List.of()));
            return new PathLevel(row.pathId(), visible.get(row.pathId()).title(), row.level(), row.masteredModules(),
                    row.totalModules(), start < all.size() ? all.get(start) : null,
                    all.subList(0, Math.min(start + 1, all.size())));
        }).toList();
        return new AssessmentResult(assessment.overallLevel(), levels, suggestedJourney(user, rows),
                assessment.finishedAt(), assessment.acceptedAt(), retryAt(assessment));
    }

    /** A que o aluno já segue ou a que melhor aproveita as trilhas que ele marcou. */
    private JourneySummary suggestedJourney(UUID user, List<PathRow> rows) {
        List<UUID> known = rows.stream().filter(PathRow::hasExperience).map(PathRow::pathId).toList();
        return journeys.of(user).map(MyJourney::journey).or(() -> catalog.journeyWith(known)).orElse(null);
    }

    /** Onde começar: uma posição entre os módulos no ar hoje, ou depois do último para quem domina todos. */
    private static int startIndex(PathRow row, List<StudyModule> all) {
        int suggested = all.stream().map(StudyModule::id).toList().indexOf(row.suggestedModuleId());
        return suggested >= 0 ? suggested : Math.min(row.masteredModules(), all.size());
    }

    /** Quem encerrou sem responder nada pode recomeçar na hora. */
    private Instant retryAt(Assessment finished) {
        return asked(finished.id()).isEmpty() ? finished.finishedAt() : finished.finishedAt().plus(COOLDOWN);
    }

    private void requireVisible(List<AssessedPath> requested) {
        Set<UUID> ids = new HashSet<>(requested.stream().map(AssessedPath::pathId).toList());
        if (ids.size() < requested.size() || catalog.paths(ids).size() < ids.size()) {
            throw ApiException.invalidField("paths", "A lista de trilhas mudou. Recarregue a página.");
        }
    }

    /** Só quem marcou alguma trilha espera perguntas. */
    private void requireQuestions(List<AssessedPath> requested) {
        List<UUID> known = requested.stream().filter(AssessedPath::hasExperience).map(AssessedPath::pathId).toList();
        if (!known.isEmpty() && modules.of(known).values().stream().flatMap(List::stream)
                .allMatch(module -> module.questions() == 0)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_PUBLISHED_QUESTIONS",
                    "As trilhas que você marcou ainda não têm questões para o nivelamento.");
        }
    }

    private static ApiException invalidStart() {
        return ApiException.invalidField("startPoints", "Um dos módulos escolhidos não faz parte do nivelamento.");
    }

    /** @param modules null se a trilha saiu do ar */
    private static List<Candidate> candidates(List<StudyModule> modules) {
        return modules == null ? List.of()
                : modules.stream().map(module -> new Candidate(module.id(), module.questions())).toList();
    }

    private static List<Given> given(List<Asked> asked, UUID path) {
        return asked.stream().filter(one -> one.pathId().equals(path) && one.correct() != null)
                .map(one -> new Given(one.moduleId(), one.correct())).toList();
    }

    private Optional<Assessment> latest(UUID user) {
        return jdbc.sql("SELECT * FROM level_assessments WHERE user_id = :user ORDER BY started_at DESC LIMIT 1")
                .param("user", user)
                .query(LevelAssessments::assessment).optional();
    }

    private Assessment find(UUID user, UUID id, String lock) {
        return jdbc.sql("SELECT * FROM level_assessments WHERE id = :id AND user_id = :user" + lock)
                .param("id", id)
                .param("user", user)
                .query(LevelAssessments::assessment).optional().orElseThrow(ApiException::notFound);
    }

    private List<PathRow> paths(UUID id) {
        return jdbc.sql("""
                        SELECT path_id, has_experience, level, mastered_modules, total_modules, suggested_module_id
                        FROM level_assessment_paths WHERE assessment_id = :id ORDER BY position""")
                .param("id", id)
                .query(PathRow.class).list();
    }

    private List<Asked> asked(UUID id) {
        return jdbc.sql("""
                        SELECT path_id, module_id, question_id, is_correct AS correct FROM level_assessment_answers
                        WHERE assessment_id = :id ORDER BY position""")
                .param("id", id)
                .query(Asked.class).list();
    }

    private static Assessment assessment(ResultSet row, int number) throws SQLException {
        OffsetDateTime finished = row.getObject("finished_at", OffsetDateTime.class);
        OffsetDateTime accepted = row.getObject("accepted_at", OffsetDateTime.class);
        String level = row.getString("overall_level");
        return new Assessment(row.getObject("id", UUID.class), finished == null ? null : finished.toInstant(),
                level == null ? null : Level.valueOf(level), accepted == null ? null : accepted.toInstant());
    }
}
