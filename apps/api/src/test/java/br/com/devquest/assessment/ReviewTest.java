package br.com.devquest.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.StudyFlow;
import br.com.devquest.StudyFlow.Path;
import br.com.devquest.assessment.ReviewItems.Item;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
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
class ReviewTest {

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
    void osIntervalosCrescemComAcertosEVoltamAUmComErro() {
        LocalDate today = LocalDate.parse("2026-12-29");
        Item item = new Item(UUID.randomUUID(), 1, today);
        for (int days : List.of(3, 7, 14, 30, 30)) {
            item = item.reviewed(true, today);
            assertThat(item).extracting(Item::intervalDays, Item::dueOn).containsExactly(days, today.plusDays(days));
        }
        assertThat(item.reviewed(false, today)).extracting(Item::intervalDays, Item::dueOn)
                .containsExactly(1, today.plusDays(1));
    }

    @Test
    void oErroDeHojeVoltaAmanhaEOAcertoEmTresDias() throws Exception {
        Path path = failed(2, 1);
        queue().andExpect(jsonPath("$.dueTotal").value(0)).andExpect(jsonPath("$.questions").isEmpty());
        String question = jdbc.sql("SELECT question_id FROM question_attempts WHERE NOT is_correct AND session_id IN "
                        + "(SELECT id FROM lesson_sessions WHERE lesson_id = ?)")
                .param(UUID.fromString(path.lessons().get(0))).query(String.class).single();
        answer(question, RIGHT).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_DUE"));

        nextDay(path);
        String body = LessonFlow.body(queue().andExpect(jsonPath("$.dueTotal").value(1))
                .andExpect(jsonPath("$.questions[0].id").value(question))
                .andExpect(jsonPath("$.questions[0].position").value(1)));
        assertThat(body).doesNotContain("Porque sim", "correctOptionIds");
        assertThat(LessonFlow.body(queue())).isEqualTo(body);

        answer(question, Map.of("order", List.of("a"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANSWER_SHAPE_INVALID"));
        Map<String, Object> request = request(question, RIGHT);
        String first = LessonFlow.body(send(request).andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.explanation").value("Porque sim."))
                .andExpect(jsonPath("$.solution.optionIds", contains("a")))
                .andExpect(jsonPath("$.nextDueOn").value(today().plusDays(3).toString()))
                .andExpect(jsonPath("$.completedMissions").isEmpty()));
        assertThat(LessonFlow.body(send(request).andExpect(status().isOk()))).isEqualTo(first);
        answer(question, RIGHT).andExpect(status().isConflict());
        queue().andExpect(jsonPath("$.dueTotal").value(0));
    }

    @Test
    void errarNaRevisaoMostraASolucaoEVoltaAmanha() throws Exception {
        Path path = failed(1, 1);
        nextDay(path);
        answer(due(10).getFirst(), WRONG).andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.solution.optionIds", contains("a")))
                .andExpect(jsonPath("$.nextDueOn").value(today().plusDays(1).toString()));
    }

    @Test
    void cincoRevisoesCumpremAMissaoUmaVez() throws Exception {
        Path path = failed(6, 6);
        // Com nada para revisar hoje, a missão de revisão nem aparece.
        study.read("/me/missions", student).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Conclua 1 lição hoje", "Conclua 5 lições nesta semana")))
                .andExpect(jsonPath("$[*].progress", contains(1, 1)));
        nextDay(path);
        study.read("/me/missions", student).andExpect(jsonPath("$[*].title",
                contains("Conclua 1 lição hoje", "Revise 5 questões hoje", "Conclua 5 lições nesta semana")));
        List<String> questions = due(5);
        assertThat(questions).hasSize(5);
        queue().andExpect(jsonPath("$.dueTotal").value(6));

        // Todas ao mesmo tempo: a quinta a terminar cumpre a missão, e só ela.
        List<Integer> completed = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(5)) {
            List<Future<List<Object>>> sent = questions.stream().map(question -> pool.submit(() -> JsonPath
                    .<List<Object>>read(LessonFlow.body(answer(question, WRONG).andExpect(status().isOk())),
                            "$.completedMissions"))).toList();
            for (Future<List<Object>> one : sent) {
                completed.add(one.get().size());
            }
        }
        assertThat(completed).containsExactlyInAnyOrder(0, 0, 0, 0, 1);
        // 20 da lição, 5 da missão da lição e 5 da revisão.
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(30));
        answer(due(1).getFirst(), RIGHT).andExpect(jsonPath("$.completedMissions").isEmpty());
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(30));
        study.read("/me/missions", student).andExpect(jsonPath("$[1].progress").value(5))
                .andExpect(jsonPath("$[1].completedAt").isNotEmpty());
    }

    @Test
    void aFilaUsaAVersaoNoArEEscondeOQueSaiu() throws Exception {
        Path path = failed(1, 1);
        nextDay(path);
        String old = due(10).getFirst();
        String lesson = path.lessons().getFirst();
        String version = JsonPath.read(LessonFlow.body(lessons.send(HttpMethod.POST, "/lessons/" + lesson + "/versions",
                Map.of(), admin).andExpect(status().isCreated())), "$.id");
        lessons.publish(version, admin);
        String current = due(10).getFirst();
        assertThat(current).isNotEqualTo(old);

        lessons.send(HttpMethod.PUT, "/learning-paths/" + path.id() + "/status", Map.of("status", "ARCHIVED"), admin)
                .andExpect(status().isOk());
        queue().andExpect(jsonPath("$.dueTotal").value(0));
        // Quem já estava com a versão antiga na tela ainda pode responder, uma vez só.
        answer(old, RIGHT).andExpect(status().isOk());
        answer(current, RIGHT).andExpect(status().isConflict());
    }

    @Test
    void cadaUmSoRevisaOQueErrou() throws Exception {
        Path path = failed(1, 1);
        nextDay(path);
        String question = due(10).getFirst();
        Cookie other = study.student();
        study.read("/me/reviews", other).andExpect(jsonPath("$.dueTotal").value(0));
        study.send(HttpMethod.POST, "/me/reviews/attempts", request(question, RIGHT), other)
                .andExpect(status().isNotFound());
        answer(UUID.randomUUID().toString(), RIGHT).andExpect(status().isNotFound());
        study.read("/me/reviews?limit=21", student).andExpect(status().isBadRequest());
        study.read("/me/reviews").andExpect(status().isUnauthorized());
        study.read("/me/missions").andExpect(status().isUnauthorized());
    }

    @Test
    void errarDeNovoALicaoTrazAQuestaoDeVoltaParaAmanha() throws Exception {
        Path path = failed(1, 1);
        jdbc.sql("UPDATE review_items SET interval_days = 30, due_on = due_on + 30 WHERE lesson_id = ?")
                .param(UUID.fromString(path.lessons().getFirst())).update();
        solve(path.lessons().getFirst(), 1);
        assertThat(jdbc.sql("SELECT interval_days || ' ' || due_on FROM review_items WHERE lesson_id = ?")
                .param(UUID.fromString(path.lessons().getFirst())).query(String.class).list())
                .containsExactly("1 " + today().plusDays(1));
    }

    /** Uma lição concluída com erros de primeira nas primeiras questões. */
    private Path failed(int questions, int misses) throws Exception {
        Path path = study.path(admin, Collections.nCopies(questions, choice()), "A");
        study.enroll(path.id(), student).andExpect(status().isOk());
        solve(path.lessons().getFirst(), misses);
        return path;
    }

    private void solve(String lesson, int misses) throws Exception {
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");
        List<String> ids = JsonPath.read(opened, "$.questions[*].id");
        for (String question : ids.subList(0, misses)) {
            study.answer(session, question, WRONG, student).andExpect(status().isOk());
        }
        for (String question : ids) {
            study.answer(session, question, RIGHT, student).andExpect(status().isOk());
        }
        study.complete(session, student).andExpect(status().isOk());
    }

    /** Faz de conta que o erro foi ontem. */
    private void nextDay(Path path) {
        jdbc.sql("UPDATE review_items SET due_on = due_on - 1 WHERE lesson_id = ?")
                .param(UUID.fromString(path.lessons().getFirst())).update();
    }

    private ResultActions queue() throws Exception {
        return study.read("/me/reviews", student).andExpect(status().isOk());
    }

    private List<String> due(int limit) throws Exception {
        return JsonPath.read(LessonFlow.body(study.read("/me/reviews?limit=" + limit, student)), "$.questions[*].id");
    }

    private ResultActions answer(String question, Object answer) throws Exception {
        return send(request(question, answer));
    }

    private ResultActions send(Map<String, Object> request) throws Exception {
        return study.send(HttpMethod.POST, "/me/reviews/attempts", request, student);
    }

    private static Map<String, Object> request(String question, Object answer) {
        return Map.of("questionId", question, "clientAttemptId", UUID.randomUUID(), "answer", answer);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }

    private static Map<String, Object> choice() {
        return Map.of("type", "SINGLE_CHOICE", "prompt", "Qual?",
                "body", Map.of("options", List.of(Map.of("id", "a", "content", "Um"),
                        Map.of("id", "b", "content", "Dois"))),
                "answerKey", Map.of("correctOptionIds", List.of("a")),
                "explanation", "Porque sim.", "skillIds", List.of());
    }
}
