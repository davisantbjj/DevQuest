package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonSessions.StudentQuestion;
import br.com.devquest.content.Catalog;
import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.StudyLessons;
import br.com.devquest.content.StudyModules;
import br.com.devquest.content.StudyModules.StudyModule;
import br.com.devquest.content.StudyQuestion;
import br.com.devquest.identity.StudentTimezones;
import br.com.devquest.progress.LessonAccess;
import br.com.devquest.progress.LessonRecords;
import br.com.devquest.progress.StudentPaths;
import br.com.devquest.progress.StudentPaths.StudentPath;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** O teste que dispensa as lições de um módulo que o aluno já domina. */
@Service
class PlacementTests {

    private static final int QUESTIONS = 10;
    private static final int PASSING_SCORE = 80;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final StudyLessons lessons;
    private final StudyModules modules;
    private final Catalog catalog;
    private final LessonAccess access;
    private final LessonRecords records;
    private final StudentPaths paths;
    private final StudentTimezones timezones;

    PlacementTests(JdbcClient jdbc, JsonMapper json, StudyLessons lessons, StudyModules modules, Catalog catalog,
            LessonAccess access, LessonRecords records, StudentPaths paths, StudentTimezones timezones) {
        this.jdbc = jdbc;
        this.json = json;
        this.lessons = lessons;
        this.modules = modules;
        this.catalog = catalog;
        this.access = access;
        this.records = records;
        this.paths = paths;
        this.timezones = timezones;
    }

    record PlacementTest(UUID id, UUID moduleId, String moduleTitle, String pathSlug,
            List<StudentQuestion> questions, int passingScore, Instant startedAt) {
    }

    /** @param created falso quando o teste já estava aberto */
    record Opened(PlacementTest test, boolean created) {
    }

    /** @param answer null conta como erro */
    record PlacementAnswer(@NotNull(message = "Diga qual é a questão.") UUID questionId, @Valid Answer answer) {
    }

    record PlacementSubmission(
            @NotNull(message = "Faltam as respostas.") @Size(max = QUESTIONS) List<@NotNull @Valid PlacementAnswer> answers) {
    }

    /**
     * @param skippedLessons lições do módulo que ficaram dispensadas
     * @param lessonsToStudy as das questões erradas, na ordem da trilha
     * @param retryAvailableAt null para quem passou
     */
    record PlacementResult(int score, boolean passed, int skippedLessons, List<LessonNode> lessonsToStudy,
            Instant retryAvailableAt, LessonNode nextLesson) {
    }

    private record Test(UUID id, UUID moduleId, Instant startedAt, Instant finishedAt, Integer score) {
    }

    /** @param correct null enquanto o teste está aberto */
    private record Item(UUID questionId, Answer answer, Boolean correct) {
    }

    /** Vale para qualquer módulo de uma trilha começada, mesmo com as lições dele ainda bloqueadas. */
    @Transactional
    public Opened start(UUID user, UUID moduleId) {
        StudyModule module = modules.find(moduleId).orElseThrow(ApiException::notFound);
        StudentPath path = access.enter(user, module.pathId());
        Optional<Test> open = open(user, moduleId);
        if (open.isPresent()) {
            return new Opened(describe(open.get(), module), false);
        }
        if (path.lessons().stream().filter(node -> module.lessons().contains(node.id()))
                .allMatch(node -> node.state().done())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "MODULE_ALREADY_DONE",
                    "Você já concluiu ou dispensou todas as lições deste módulo.");
        }
        if (failedAt(user, moduleId).map(at -> nextDay(user, at)).filter(Instant.now()::isBefore).isPresent()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PLACEMENT_COOLDOWN",
                    "Você já fez este teste hoje. Tente de novo amanhã.");
        }
        List<UUID> questions = modules.draw(moduleId, List.of(), QUESTIONS);
        if (questions.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_PUBLISHED_QUESTIONS",
                    "Este módulo ainda não tem questões para um teste.");
        }
        // O índice one_open_placement_test impede um segundo teste aberto, se dois pedidos chegarem juntos.
        Optional<UUID> created = jdbc.sql("""
                        INSERT INTO placement_tests (user_id, module_id) VALUES (:user, :module)
                        ON CONFLICT (user_id, module_id) WHERE finished_at IS NULL DO NOTHING RETURNING id""")
                .param("user", user)
                .param("module", moduleId)
                .query(UUID.class).optional();
        created.ifPresent(id -> {
            for (int i = 0; i < questions.size(); i++) {
                jdbc.sql("""
                                INSERT INTO placement_test_questions (test_id, question_id, position)
                                VALUES (:test, :question, :position)""")
                        .param("test", id)
                        .param("question", questions.get(i))
                        .param("position", i + 1)
                        .update();
            }
        });
        return new Opened(describe(open(user, moduleId).orElseThrow(ApiException::notFound), module),
                created.isPresent());
    }

    /** Só enquanto está aberto. */
    @Transactional(readOnly = true)
    public PlacementTest get(UUID user, UUID id) {
        Test test = find(user, id, "");
        if (test.finishedAt() != null) {
            throw ApiException.notFound();
        }
        return describe(test, modules.find(test.moduleId()).orElseThrow(ApiException::notFound));
    }

    /** Corrige tudo de uma vez. Reenviar as mesmas respostas devolve o mesmo resultado. */
    @Transactional
    public PlacementResult submit(UUID user, UUID id, PlacementSubmission request) {
        Test test = find(user, id, " FOR UPDATE");
        StudyModule module = modules.find(test.moduleId()).orElseThrow(ApiException::notFound);
        Map<UUID, Answer> answers = new HashMap<>();
        List<Item> items = items(id);
        Set<UUID> asked = items.stream().map(Item::questionId).collect(Collectors.toSet());
        for (PlacementAnswer given : request.answers()) {
            if (!asked.contains(given.questionId()) || answers.containsKey(given.questionId())) {
                throw ApiException.invalidField("answers", "As respostas não combinam com o teste. Recarregue a página.");
            }
            answers.put(given.questionId(), given.answer());
        }
        if (test.finishedAt() != null) {
            if (!items.stream().allMatch(item -> Objects.equals(item.answer(), answers.get(item.questionId())))) {
                throw new ApiException(HttpStatus.CONFLICT, "TEST_ALREADY_SUBMITTED", "Você já entregou este teste.");
            }
            return result(user, module, items, test.score(), test.finishedAt());
        }
        List<Item> graded = items.stream().map(item -> grade(item.questionId(), answers.get(item.questionId())))
                .toList();
        for (Item item : graded) {
            jdbc.sql("""
                            UPDATE placement_test_questions SET answer = CAST(:answer AS jsonb), is_correct = :correct
                            WHERE test_id = :test AND question_id = :question""")
                    .param("answer", item.answer() == null ? null : json.writeValueAsString(item.answer()), Types.VARCHAR)
                    .param("correct", item.correct())
                    .param("test", id)
                    .param("question", item.questionId())
                    .update();
        }
        int score = (int) (graded.stream().filter(Item::correct).count() * 100 / graded.size());
        Instant at = jdbc.sql("""
                        UPDATE placement_tests SET finished_at = now(), score = :score, passed = :passed
                        WHERE id = :id RETURNING finished_at""")
                .param("score", score)
                .param("passed", score >= PASSING_SCORE)
                .param("id", id)
                .query(OffsetDateTime.class).single().toInstant();
        if (score >= PASSING_SCORE) {
            records.skip(user, module.pathId(), module.lessons(), at);
        }
        return result(user, module, graded, score, at);
    }

    private Item grade(UUID questionId, Answer answer) {
        return new Item(questionId, answer,
                answer != null && lessons.question(questionId).orElseThrow().accepts(answer));
    }

    private PlacementResult result(UUID user, StudyModule module, List<Item> items, int score, Instant at) {
        boolean passed = score >= PASSING_SCORE;
        StudentPath path = paths.of(user, catalog.paths(List.of(module.pathId()))).getFirst();
        Set<UUID> missed = Set.copyOf(modules.lessonsOf(
                items.stream().filter(item -> !item.correct()).map(Item::questionId).toList()).values());
        int skipped = !passed ? 0 : (int) path.lessons().stream()
                .filter(node -> node.state() == Catalog.LessonState.SKIPPED && module.lessons().contains(node.id()))
                .count();
        return new PlacementResult(score, passed, skipped,
                path.lessons().stream().filter(node -> missed.contains(node.id())).toList(),
                passed ? null : nextDay(user, at), path.nextLesson());
    }

    private PlacementTest describe(Test test, StudyModule module) {
        String slug = catalog.paths(List.of(module.pathId())).getFirst().slug();
        List<Item> items = items(test.id());
        List<StudentQuestion> questions = new ArrayList<>();
        for (Item item : items) {
            StudyQuestion question = lessons.question(item.questionId()).orElseThrow();
            questions.add(StudentQuestion.unanswered(question, questions.size() + 1, test.id()));
        }
        return new PlacementTest(test.id(), module.id(), module.title(), slug, questions, PASSING_SCORE, test.startedAt());
    }

    /** O começo do dia seguinte, no fuso do aluno. */
    private Instant nextDay(UUID user, Instant at) {
        return timezones.day(user, at).plusDays(1).atStartOfDay(timezones.of(user)).toInstant();
    }

    private Optional<Instant> failedAt(UUID user, UUID module) {
        return jdbc.sql("""
                        SELECT finished_at FROM placement_tests
                        WHERE user_id = :user AND module_id = :module AND NOT passed
                        ORDER BY finished_at DESC LIMIT 1""")
                .param("user", user)
                .param("module", module)
                .query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant);
    }

    private Optional<Test> open(UUID user, UUID module) {
        return jdbc.sql("SELECT * FROM placement_tests WHERE user_id = :user AND module_id = :module "
                        + "AND finished_at IS NULL")
                .param("user", user)
                .param("module", module)
                .query(PlacementTests::test).optional();
    }

    private Test find(UUID user, UUID id, String lock) {
        return jdbc.sql("SELECT * FROM placement_tests WHERE id = :id AND user_id = :user" + lock)
                .param("id", id)
                .param("user", user)
                .query(PlacementTests::test).optional().orElseThrow(ApiException::notFound);
    }

    private List<Item> items(UUID test) {
        return jdbc.sql("SELECT * FROM placement_test_questions WHERE test_id = :test ORDER BY position")
                .param("test", test)
                .query((row, number) -> {
                    String answer = row.getString("answer");
                    return new Item(row.getObject("question_id", UUID.class),
                            answer == null ? null : json.readValue(answer, Answer.class),
                            row.getObject("is_correct", Boolean.class));
                })
                .list();
    }

    private static Test test(ResultSet row, int number) throws SQLException {
        OffsetDateTime finished = row.getObject("finished_at", OffsetDateTime.class);
        return new Test(row.getObject("id", UUID.class), row.getObject("module_id", UUID.class),
                row.getObject("started_at", OffsetDateTime.class).toInstant(),
                finished == null ? null : finished.toInstant(), row.getObject("score", Integer.class));
    }
}
