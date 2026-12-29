package br.com.devquest.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.StudyFlow;
import br.com.devquest.StudyFlow.Path;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class})
class LessonSessionTest {

    private static final Map<String, Object> RIGHT = Map.of("optionIds", List.of("a"));
    private static final Map<String, Object> WRONG = Map.of("optionIds", List.of("b"));

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

    @Autowired
    private JdbcClient jdbc;

    private Cookie admin;
    private Cookie student;

    @BeforeEach
    void entra() throws Exception {
        admin = accounts.staffSession("ADMIN");
        student = study.student();
    }

    @Test
    void oGabaritoSoSaiDepoisDoAcertoOuDoTerceiroErro() throws Exception {
        String lesson = enrolled(choice(), choice()).lessons().get(0);
        String opened = LessonFlow.body(study.open(lesson, student).andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions[0].body.options[*].id", containsInAnyOrder("a", "b", "c")))
                .andExpect(jsonPath("$.questions[0].hasHint").value(true))
                .andExpect(jsonPath("$.questions[0].lastAttempt").isEmpty()));
        assertHidden(opened);
        String session = JsonPath.read(opened, "$.id");
        String first = JsonPath.read(opened, "$.questions[0].id");
        String second = JsonPath.read(opened, "$.questions[1].id");

        for (int number = 1; number <= 2; number++) {
            answer(session, first, WRONG).andExpect(status().isOk())
                    .andExpect(jsonPath("$.correct").value(false))
                    .andExpect(jsonPath("$.attemptNumber").value(number))
                    .andExpect(jsonPath("$.feedback").value("Comentário do b."))
                    .andExpect(jsonPath("$.hint").value("Olhe de novo."))
                    .andExpect(jsonPath("$.explanation").isEmpty())
                    .andExpect(jsonPath("$.solution").isEmpty())
                    .andExpect(jsonPath("$.remainingQuestions").value(2));
        }
        study.read("/lesson-sessions/" + session, student)
                .andExpect(jsonPath("$.questions[0].lastAttempt.result.solution").isEmpty())
                .andExpect(jsonPath("$.questions[0].lastAttempt.result.explanation").isEmpty());
        answer(session, first, WRONG)
                .andExpect(jsonPath("$.explanation").value("A explicação secreta."))
                .andExpect(jsonPath("$.solution.optionIds", contains("a")))
                .andExpect(jsonPath("$.remainingQuestions").value(2));
        // Ver a solução não resolve a questão.
        answer(session, first, RIGHT).andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.remainingQuestions").value(1));
        answer(session, second, RIGHT).andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.hint").isEmpty())
                .andExpect(jsonPath("$.explanation").value("A explicação secreta."))
                .andExpect(jsonPath("$.remainingQuestions").value(0));
        answer(session, second, RIGHT).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUESTION_ALREADY_RESOLVED"));
    }

    @Test
    void retomaDeOndeParouEmQualquerAparelho() throws Exception {
        String lesson = enrolled(choice(), order()).lessons().get(0);
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");
        answer(session, JsonPath.read(opened, "$.questions[0].id"), RIGHT);

        String again = LessonFlow.body(study.open(lesson, student).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(session))
                .andExpect(jsonPath("$.questions[0].resolved").value(true))
                .andExpect(jsonPath("$.questions[0].attempts").value(1))
                .andExpect(jsonPath("$.questions[0].lastAttempt.answer.optionIds", contains("a")))
                .andExpect(jsonPath("$.questions[0].lastAttempt.result.explanation").value("A explicação secreta."))
                .andExpect(jsonPath("$.questions[1].resolved").value(false)));
        List<String> before = JsonPath.read(opened, "$.questions[*].body..id");
        List<String> after = JsonPath.read(again, "$.questions[*].body..id");
        assertThat(after).isEqualTo(before);
        List<String> blocks = JsonPath.read(again, "$.questions[1].body.blocks[*].id");
        assertThat(blocks).isNotEqualTo(List.of("a", "b", "c"));
    }

    @Test
    void reenvioDevolveOMesmoResultadoSemContarDeNovo() throws Exception {
        String lesson = enrolled(choice()).lessons().get(0);
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");
        String question = JsonPath.read(opened, "$.questions[0].id");
        Map<String, Object> request = Map.of(
                "questionId", question, "clientAttemptId", UUID.randomUUID(), "answer", WRONG);

        String first = LessonFlow.body(send(session, request));
        assertThat(LessonFlow.body(send(session, request).andExpect(status().isOk()))).isEqualTo(first);

        // Dois cliques ao mesmo tempo, com o mesmo código, e outros com códigos diferentes.
        Map<String, Object> twice = new HashMap<>(request);
        twice.put("clientAttemptId", UUID.randomUUID());
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> sent = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                sent.add(pool.submit(() -> send(session, twice).andReturn().getResponse().getStatus()));
                sent.add(pool.submit(() -> answer(session, question, WRONG).andReturn().getResponse().getStatus()));
            }
            for (Future<Integer> status : sent) {
                statuses.add(status.get());
            }
        }
        assertThat(statuses).containsOnly(200);
        assertThat(jdbc.sql("SELECT attempt_number FROM question_attempts WHERE session_id = ? ORDER BY 1")
                .param(UUID.fromString(session)).query(Integer.class).list()).containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test
    void doisPedidosAoMesmoTempoAbremUmaPassagemSo() throws Exception {
        String lesson = enrolled(choice()).lessons().get(0);
        List<String> ids = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<String>> opened = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                opened.add(pool.submit(() -> JsonPath.read(LessonFlow.body(study.open(lesson, student)), "$.id")));
            }
            for (Future<String> id : opened) {
                ids.add(id.get());
            }
        }
        assertThat(ids).hasSize(4).containsOnly(ids.getFirst());
    }

    @Test
    void versaoNovaNoMeioNaoMudaALicaoDeQuemJaComecou() throws Exception {
        Path path = enrolled(choice());
        String lesson = path.lessons().get(0);
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");

        String next = JsonPath.read(LessonFlow.body(lessons.post("/lessons/" + lesson + "/versions", Map.of(), admin)
                .andExpect(status().isCreated())), "$.id");
        lessons.save(next, LessonFlow.input(0, "Título novo"), admin).andExpect(status().isOk());
        lessons.publish(next, admin);

        study.open(lesson, student).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(session))
                .andExpect(jsonPath("$.lessonVersion").value(1))
                .andExpect(jsonPath("$.title").value("A"));
        answer(session, JsonPath.read(opened, "$.questions[0].id"), RIGHT).andExpect(status().isOk());
        study.complete(session, student).andExpect(status().isOk());
        study.open(lesson, student).andExpect(status().isCreated())
                .andExpect(jsonPath("$.lessonVersion").value(2))
                .andExpect(jsonPath("$.questions").isEmpty());
    }

    @Test
    void bloqueadaSemMatriculaOuDeOutraPessoaNaoAbre() throws Exception {
        Path path = study.path(admin, List.of(choice()), "A", "B");
        study.open(path.lessons().get(0), student).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));
        study.enroll(path.id(), student);
        study.open(path.lessons().get(1), student).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("LESSON_LOCKED"));
        study.open(UUID.randomUUID().toString(), student).andExpect(status().isNotFound());

        String opened = LessonFlow.body(study.open(path.lessons().get(0), student));
        String session = JsonPath.read(opened, "$.id");
        String question = JsonPath.read(opened, "$.questions[0].id");
        Cookie intruder = study.student();
        study.read("/lesson-sessions/" + session, intruder).andExpect(status().isNotFound());
        study.send(HttpMethod.POST, "/lesson-sessions/" + session + "/attempts", attempt(question, RIGHT), intruder)
                .andExpect(status().isNotFound());
        study.read("/lesson-sessions/" + session).andExpect(status().isUnauthorized());

        answer(session, question, RIGHT).andExpect(status().isOk());
        study.complete(session, student).andExpect(status().isOk());
        answer(session, question, RIGHT).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_COMPLETED"));
    }

    @Test
    void respostaQueNaoCombinaERecusadaENaoConta() throws Exception {
        String opened = LessonFlow.body(study.open(enrolled(choice()).lessons().get(0), student));
        String session = JsonPath.read(opened, "$.id");
        String question = JsonPath.read(opened, "$.questions[0].id");

        for (Object bad : List.of(Map.of("order", List.of("a")), Map.of("optionIds", List.of("z")),
                Map.of("optionIds", List.of()))) {
            answer(session, question, bad).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ANSWER_SHAPE_INVALID"));
        }
        answer(session, question, Map.of("blanks", Map.of("1", "x".repeat(201)))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        answer(session, UUID.randomUUID().toString(), RIGHT).andExpect(status().isNotFound());
        answer(session, question, RIGHT).andExpect(jsonPath("$.attemptNumber").value(1));
    }

    private Path enrolled(Object... questions) throws Exception {
        Path path = study.path(admin, List.of(questions), "A");
        study.enroll(path.id(), student).andExpect(status().isOk());
        return path;
    }

    private ResultActions answer(String session, String question, Object answer) throws Exception {
        return send(session, attempt(question, answer));
    }

    private ResultActions send(String session, Object attempt) throws Exception {
        return study.send(HttpMethod.POST, "/lesson-sessions/" + session + "/attempts", attempt, student);
    }

    private static Map<String, Object> attempt(String question, Object answer) {
        return Map.of("questionId", question, "clientAttemptId", UUID.randomUUID(), "answer", answer);
    }

    private static void assertHidden(String body) {
        assertThat(body).doesNotContain("answerKey", "correctOptionIds", "secreta", "Comentário do", "Olhe de novo");
    }

    private static Map<String, Object> choice() {
        return Map.of("type", "SINGLE_CHOICE", "prompt", "Qual?", "body", Map.of("options", options()),
                "answerKey", Map.of("correctOptionIds", List.of("a"), "feedbackByOption", Map.of("b", "Comentário do b.")),
                "hint", "Olhe de novo.", "explanation", "A explicação secreta.", "skillIds", List.of());
    }

    private static Map<String, Object> order() {
        return Map.of("type", "ORDER_BLOCKS", "prompt", "Ordene.", "body", Map.of("blocks", options()),
                "answerKey", Map.of("acceptedOrders", List.of(List.of("a", "b", "c"))),
                "explanation", "Porque sim.", "skillIds", List.of());
    }

    private static List<Map<String, String>> options() {
        return List.of(Map.of("id", "a", "content", "Um"), Map.of("id", "b", "content", "Dois"),
                Map.of("id", "c", "content", "Três"));
    }
}
