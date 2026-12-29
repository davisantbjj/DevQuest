package br.com.devquest.assessment;

import static br.com.devquest.PlacementFlow.RIGHT;
import static br.com.devquest.PlacementFlow.WRONG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.PlacementFlow;
import br.com.devquest.PlacementFlow.Path;
import br.com.devquest.StudyFlow;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class, PlacementFlow.class})
class PlacementTestTest {

    private static final String STATES = "$.modules[*].units[*].lessons[*].state";

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

    @Autowired
    private PlacementFlow placement;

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
    void passarDispensaOModuloSemXpEAbreOSeguinte() throws Exception {
        Path path = placement.path(admin, 3, 5);
        study.enroll(path.id(), student);
        String body = LessonFlow.body(start(path.modules().get(1)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions", hasSize(5)))
                .andExpect(jsonPath("$.questions[0].hasHint").value(false))
                .andExpect(jsonPath("$.pathSlug").value(path.slug())).andExpect(jsonPath("$.passingScore").value(80)));
        assertThat(body).doesNotContain("Porque sim", "correctOptionIds", "Pense.");
        // Abrir de novo, ou recarregar, traz o mesmo teste.
        assertThat(LessonFlow.body(start(path.modules().get(1)).andExpect(status().isOk()))).isEqualTo(body);
        String id = JsonPath.read(body, "$.id");
        assertThat(LessonFlow.body(study.read("/placement-tests/" + id, student))).isEqualTo(body);

        // 4 de 5 dá 80%, o mínimo.
        Object answers = answers(body, 4);
        String result = LessonFlow.body(submit(id, answers).andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(80)).andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.skippedLessons").value(1))
                .andExpect(jsonPath("$.retryAvailableAt").isEmpty())
                .andExpect(jsonPath("$.nextLesson.id").value(path.lessons().get(0))));
        assertThat(LessonFlow.body(submit(id, answers).andExpect(status().isOk()))).isEqualTo(result);
        submit(id, answers(body, 5)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TEST_ALREADY_SUBMITTED"));
        study.read("/placement-tests/" + id, student).andExpect(status().isNotFound());

        study.read("/learning-paths/" + path.slug(), student)
                .andExpect(jsonPath(STATES, contains("AVAILABLE", "SKIPPED", "AVAILABLE")))
                .andExpect(jsonPath("$.path.enrollment.completedLessons").value(0))
                .andExpect(jsonPath("$.path.enrollment.skippedLessons").value(1))
                .andExpect(jsonPath("$.path.enrollment.progressPercent").value(33));
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(0))
                .andExpect(jsonPath("$.studiedToday").value(false));
        start(path.modules().get(1)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MODULE_ALREADY_DONE"));
    }

    @Test
    void naoPassarMostraOQueEstudarEDeixaTentarAmanha() throws Exception {
        Path path = placement.path(admin, 2, 2);
        study.enroll(path.id(), student);
        String body = LessonFlow.body(start(path.modules().get(0)));
        String id = JsonPath.read(body, "$.id");
        ZoneId zone = ZoneId.of("America/Sao_Paulo");
        // Sem resposta conta como erro.
        submit(id, List.of()).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(0))
                .andExpect(jsonPath("$.passed").value(false)).andExpect(jsonPath("$.skippedLessons").value(0))
                .andExpect(jsonPath("$.lessonsToStudy[*].id", contains(path.lessons().get(0))))
                .andExpect(jsonPath("$.retryAvailableAt")
                        .value(LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toString()));
        start(path.modules().get(0)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PLACEMENT_COOLDOWN"));
        // Os outros módulos continuam disponíveis, e amanhã este também.
        start(path.modules().get(1)).andExpect(status().isCreated());
        jdbc.sql("UPDATE placement_tests SET finished_at = finished_at - interval '1 day' WHERE id = ?")
                .param(UUID.fromString(id)).update();
        start(path.modules().get(0)).andExpect(status().isCreated());
    }

    @Test
    void aLicaoDispensadaContinuaAbertaEPagaXpAoSerConcluida() throws Exception {
        Path path = placement.path(admin, 1, 1);
        study.enroll(path.id(), student);
        // Com a lição pela metade, a dispensa vale do mesmo jeito.
        study.open(path.lessons().get(0), student).andExpect(status().isCreated());
        pass(path.modules().get(0));
        study.read("/me/enrollments", student).andExpect(jsonPath("$[0].path.enrollment.status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].path.enrollment.progressPercent").value(100))
                .andExpect(jsonPath("$[0].nextLesson").isEmpty());
        // Uma trilha só dispensada não rende a conquista de trilha.
        study.read("/me/achievements", student)
                .andExpect(jsonPath("$[?(@.code == 'FIRST_PATH')].progress", contains(0)));

        String opened = LessonFlow.body(study.open(path.lessons().get(0), student).andExpect(status().isOk()));
        study.read("/learning-paths/" + path.slug(), student).andExpect(jsonPath(STATES, contains("SKIPPED")));
        String session = JsonPath.read(opened, "$.id");
        study.answer(session, JsonPath.read(opened, "$.questions[0].id"), RIGHT, student).andExpect(status().isOk());
        study.complete(session, student).andExpect(status().isOk())
                .andExpect(jsonPath("$.firstCompletion").value(true)).andExpect(jsonPath("$.xpEarned").value(30));
        study.read("/learning-paths/" + path.slug(), student).andExpect(jsonPath(STATES, contains("COMPLETED")));
        study.read("/me/achievements", student)
                .andExpect(jsonPath("$[?(@.code == 'FIRST_PATH')].progress", contains(1)));
    }

    @Test
    void recusaOQueNaoCombina() throws Exception {
        Path path = placement.path(admin, 1, 2);
        start(path.modules().get(0)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));
        start(UUID.randomUUID().toString()).andExpect(status().isNotFound());
        study.enroll(path.id(), student);
        String body = LessonFlow.body(start(path.modules().get(0)));
        String id = JsonPath.read(body, "$.id");
        List<String> ids = JsonPath.read(body, "$.questions[*].id");
        submit(id, List.of(answer(UUID.randomUUID().toString(), RIGHT))).andExpect(status().isBadRequest());
        submit(id, List.of(answer(ids.get(0), RIGHT), answer(ids.get(0), RIGHT))).andExpect(status().isBadRequest());
        submit(id, List.of(answer(ids.get(0), Map.of("order", List.of("a"))))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANSWER_SHAPE_INVALID"));

        Cookie other = study.student();
        study.read("/placement-tests/" + id, other).andExpect(status().isNotFound());
        study.send(HttpMethod.POST, "/placement-tests/" + id + "/submission", Map.of("answers", List.of()), other)
                .andExpect(status().isNotFound());
        study.read("/placement-tests/" + id).andExpect(status().isUnauthorized());

        Path reading = placement.path(admin, 1, 0);
        study.enroll(reading.id(), student);
        start(reading.modules().get(0)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NO_PUBLISHED_QUESTIONS"));
    }

    @Test
    void sorteiaDezPassandoPorTodasAsLicoes() throws Exception {
        String path = lessons.path(admin);
        String unit = lessons.unitIn(path, admin);
        for (String title : List.of("A", "B", "C")) {
            lessons.publishedLesson(unit, title, Collections.nCopies(title.equals("A") ? 12 : 2,
                    PlacementFlow.choice(List.of())), admin);
        }
        String slug = lessons.publishPath(path, admin);
        String module = JsonPath.read(LessonFlow.body(study.read("/learning-paths/" + slug)), "$.modules[0].id");
        study.enroll(path, student);
        String body = LessonFlow.body(start(module).andExpect(jsonPath("$.questions", hasSize(10))));
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM placement_test_questions t JOIN questions q ON q.id = t.question_id
                        WHERE t.test_id = ? GROUP BY q.lesson_version_id ORDER BY 1""")
                .param(UUID.fromString(JsonPath.read(body, "$.id"))).query(Integer.class).list())
                .containsExactly(2, 2, 6);
    }

    private void pass(String module) throws Exception {
        String body = LessonFlow.body(start(module));
        int all = JsonPath.<List<Object>>read(body, "$.questions").size();
        submit(JsonPath.read(body, "$.id"), answers(body, all)).andExpect(jsonPath("$.passed").value(true));
    }

    private ResultActions start(String module) throws Exception {
        return study.send(HttpMethod.POST, "/modules/" + module + "/placement-tests", Map.of(), student);
    }

    private ResultActions submit(String test, Object answers) throws Exception {
        return study.send(HttpMethod.POST, "/placement-tests/" + test + "/submission", Map.of("answers", answers),
                student);
    }

    private static List<Object> answers(String test, int right) {
        List<String> ids = JsonPath.read(test, "$.questions[*].id");
        List<Object> answers = new ArrayList<>();
        for (String id : ids) {
            answers.add(answer(id, answers.size() < right ? RIGHT : WRONG));
        }
        return answers;
    }

    private static Map<String, Object> answer(String question, Object answer) {
        Map<String, Object> result = new HashMap<>();
        result.put("questionId", question);
        result.put("answer", answer);
        return result;
    }
}
