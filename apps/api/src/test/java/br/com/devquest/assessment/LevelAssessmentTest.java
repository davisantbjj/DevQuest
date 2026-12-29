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
class LevelAssessmentTest {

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
    void achaONivelRetomaEComecaDoPontoSugerido() throws Exception {
        Path known = placement.path(admin, 3, 3);
        Path unknown = placement.path(admin, 2, 2);
        String state = LessonFlow.body(start(new Known(known.id(), true), new Known(unknown.id(), false))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.answered").value(0))
                .andExpect(jsonPath("$.maxQuestions").value(4)).andExpect(jsonPath("$.result").isEmpty())
                .andExpect(jsonPath("$.nextQuestion.position").value(1)));
        assertThat(state).doesNotContain("Porque sim", "correctOptionIds", "Pense.");
        assertThat(moduleOf(question(state))).isEqualTo(known.modules().get(1));
        // Fechar e voltar continua na mesma pergunta.
        assertThat(LessonFlow.body(start(new Known(unknown.id(), true)).andExpect(status().isOk()))).isEqualTo(state);
        assertThat(LessonFlow.body(study.read("/me/level-assessments/latest", student))).isEqualTo(state);

        // Dois acertos no meio sobem; "não sei" no último encerra.
        String second = LessonFlow.body(answer(state, RIGHT).andExpect(status().isOk()));
        assertThat(moduleOf(question(second))).isEqualTo(known.modules().get(1));
        assertThat(question(second)).isNotEqualTo(question(state));
        // Repetir o envio da última não conta duas vezes; responder outra que não é a atual, não pode.
        assertThat(LessonFlow.body(answer(state, RIGHT).andExpect(status().isOk()))).isEqualTo(second);
        send("/answers", state, body(UUID.randomUUID().toString(), RIGHT)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_CURRENT_QUESTION"));
        accept(state, List.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSESSMENT_NOT_FINISHED"));
        String third = LessonFlow.body(answer(second, RIGHT));
        assertThat(moduleOf(question(third))).isEqualTo(known.modules().get(2));
        answer(third, null).andExpect(jsonPath("$.nextQuestion").isEmpty()).andExpect(jsonPath("$.answered").value(3))
                .andExpect(jsonPath("$.result.overallLevel").value("BASIC"))
                .andExpect(jsonPath("$.result.paths[*].pathId", contains(known.id(), unknown.id())))
                .andExpect(jsonPath("$.result.paths[*].level", contains("INTERMEDIATE", "BEGINNER")))
                .andExpect(jsonPath("$.result.paths[*].masteredModules", contains(2, 0)))
                .andExpect(jsonPath("$.result.paths[*].totalModules", contains(3, 2)))
                .andExpect(jsonPath("$.result.paths[0].suggestedModule.id").value(known.modules().get(2)))
                .andExpect(jsonPath("$.result.paths[0].startOptions", hasSize(3)))
                .andExpect(jsonPath("$.result.paths[1].startOptions", hasSize(1)));
        // A resposta final repetida ainda traz o resultado; outra, não.
        answer(third, null).andExpect(status().isOk()).andExpect(jsonPath("$.result.overallLevel").value("BASIC"));
        send("/answers", state, body(question(state), RIGHT)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSESSMENT_FINISHED"));

        accept(state, List.of()).andExpect(status().isOk()).andExpect(jsonPath("$.skippedLessons").value(2))
                .andExpect(jsonPath("$.journey").isEmpty());
        accept(state, List.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_ACCEPTED"));
        study.read("/learning-paths/" + known.slug(), student)
                .andExpect(jsonPath(STATES, contains("SKIPPED", "SKIPPED", "AVAILABLE")));
        study.read("/me/enrollments", student).andExpect(jsonPath("$[*].path.id", contains(known.id())))
                .andExpect(jsonPath("$[0].nextLesson.id").value(known.lessons().get(2)));
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(0));

        // Refazer, só depois de 7 dias.
        start(new Known(known.id(), true)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ASSESSMENT_COOLDOWN"));
        jdbc.sql("""
                        UPDATE level_assessments SET started_at = started_at - interval '7 days',
                          finished_at = finished_at - interval '7 days' WHERE id = ?""")
                .param(UUID.fromString(id(state))).update();
        String again = LessonFlow.body(start(new Known(known.id(), true)).andExpect(status().isCreated()));
        // Ir pior agora não bloqueia o que já estava aberto.
        String lower = LessonFlow.body(answer(again, WRONG));
        answer(lower, WRONG).andExpect(jsonPath("$.result.overallLevel").value("BEGINNER"));
        accept(again, List.of()).andExpect(jsonPath("$.skippedLessons").value(0));
        study.read("/learning-paths/" + known.slug(), student)
                .andExpect(jsonPath(STATES, contains("SKIPPED", "SKIPPED", "AVAILABLE")));
    }

    @Test
    void daParaComecarAntesMasNaoDepoisDoSugerido() throws Exception {
        Path path = placement.path(admin, 3, 1);
        String state = LessonFlow.body(start(new Known(path.id(), true)));
        String finished = LessonFlow.body(answer(state, RIGHT));
        answer(finished, WRONG).andExpect(
                jsonPath("$.result.paths[0].suggestedModule.id").value(path.modules().get(2)));
        Path other = placement.path(admin, 1, 1);
        accept(state, List.of(point(other, 0))).andExpect(status().isBadRequest());
        accept(state, List.of(Map.of("pathId", path.id(), "moduleId", other.modules().get(0))))
                .andExpect(status().isBadRequest());
        accept(state, List.of(point(path, 1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.skippedLessons").value(1));
        study.read("/learning-paths/" + path.slug(), student)
                .andExpect(jsonPath(STATES, contains("SKIPPED", "AVAILABLE", "LOCKED")));

        student = study.student();
        String low = LessonFlow.body(start(new Known(path.id(), true)));
        String result = LessonFlow.body(answer(LessonFlow.body(answer(low, WRONG)), RIGHT));
        assertThat(JsonPath.<String>read(result, "$.result.paths[0].level")).isEqualTo("BASIC");
        accept(low, List.of(point(path, 2))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("START_AFTER_SUGGESTED"));
    }

    @Test
    void semJornadaComATrilhaMarcadaNaoSugereNenhuma() throws Exception {
        Path alone = placement.path(admin, 1, 1);
        answer(LessonFlow.body(start(new Known(alone.id(), true))), RIGHT)
                .andExpect(jsonPath("$.result.suggestedJourney").isEmpty());
    }

    @Test
    void quemDominaTudoTerminaATrilhaEAJornadaSegueParaASeguinte() throws Exception {
        Path first = placement.path(admin, 1, 2);
        Path second = placement.path(admin, 1, 0);
        String journey = JsonPath.read(LessonFlow.body(lessons.post("/journeys", Map.of("slug", LessonFlow.newSlug(),
                "title", "Do zero", "description", "", "status", "PUBLISHED",
                "pathIds", List.of(first.id(), second.id())), admin).andExpect(status().isCreated())), "$.id");
        String state = LessonFlow.body(start(new Known(first.id(), true), new Known(second.id(), false)));
        answer(LessonFlow.body(answer(state, RIGHT)), RIGHT)
                .andExpect(jsonPath("$.result.paths[0].level").value("ADVANCED"))
                .andExpect(jsonPath("$.result.paths[0].suggestedModule").isEmpty())
                .andExpect(jsonPath("$.result.paths[0].startOptions", hasSize(1)))
                .andExpect(jsonPath("$.result.suggestedJourney.id").value(journey));
        study.send(HttpMethod.POST, "/level-assessments/" + id(state) + "/acceptance",
                        Map.of("startPoints", List.of(), "journeyId", journey), student)
                .andExpect(status().isOk()).andExpect(jsonPath("$.journey.progressPercent").value(50))
                .andExpect(jsonPath("$.journey.completedPaths").value(1))
                .andExpect(jsonPath("$.journey.nextLesson.id").value(second.lessons().get(0)));
        study.read("/me/dashboard", student).andExpect(status().isOk())
                .andExpect(jsonPath("$.journey.nextLesson.id").value(second.lessons().get(0)))
                .andExpect(jsonPath("$.enrollments", hasSize(2)))
                .andExpect(jsonPath("$.missions[0].title").value("Conclua 1 lição hoje"))
                .andExpect(jsonPath("$.stats.totalXp").value(0)).andExpect(jsonPath("$.reviewsDue").value(0));
    }

    @Test
    void daParaEncerrarAntesEComecarDoZeroSemPerguntas() throws Exception {
        Path path = placement.path(admin, 3, 2);
        String state = LessonFlow.body(start(new Known(path.id(), true)));
        // Encerrar sem responder não prende ninguém por 7 dias.
        send("/finish", state, Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.overallLevel").value("BEGINNER"));
        String again = LessonFlow.body(start(new Known(path.id(), true)).andExpect(status().isCreated()));
        answer(again, RIGHT);
        // Um acerto só não basta para dominar o módulo.
        String result = LessonFlow.body(send("/finish", again, Map.of())
                .andExpect(jsonPath("$.answered").value(1)).andExpect(jsonPath("$.nextQuestion").isEmpty())
                .andExpect(jsonPath("$.result.paths[0].masteredModules").value(0)));
        assertThat(LessonFlow.body(send("/finish", again, Map.of()))).isEqualTo(result);

        student = study.student();
        String zero = LessonFlow.body(start(new Known(path.id(), false)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxQuestions").value(0))
                .andExpect(jsonPath("$.result.overallLevel").value("BEGINNER")));
        accept(zero, List.of()).andExpect(jsonPath("$.skippedLessons").value(0));
        study.read("/me/enrollments", student).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void recusaOQueNaoCombina() throws Exception {
        study.read("/me/level-assessments/latest", student).andExpect(status().isNotFound());
        study.read("/me/level-assessments/latest").andExpect(status().isUnauthorized());
        study.read("/me/dashboard").andExpect(status().isUnauthorized());
        start().andExpect(status().isBadRequest());
        start(new Known(UUID.randomUUID().toString(), true)).andExpect(status().isBadRequest());
        Path reading = placement.path(admin, 1, 0);
        start(new Known(reading.id(), true), new Known(reading.id(), true)).andExpect(status().isBadRequest());
        start(new Known(reading.id(), true)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NO_PUBLISHED_QUESTIONS"));

        Path path = placement.path(admin, 1, 1);
        String state = LessonFlow.body(start(new Known(path.id(), true)));
        answer(state, Map.of("order", List.of("a"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANSWER_SHAPE_INVALID"));
        study.read("/level-assessments/" + id(state), study.student()).andExpect(status().isNotFound());
    }

    @Test
    void apagarUmModuloQueJaFoiTestadoNaoFalha() throws Exception {
        Path path = placement.path(admin, 2, 1);
        String state = LessonFlow.body(start(new Known(path.id(), true)));
        answer(LessonFlow.body(answer(state, RIGHT)), WRONG);
        jdbc.sql("UPDATE units SET module_id = ?, position = 9 WHERE module_id = ?")
                .param(UUID.fromString(path.modules().get(0))).param(UUID.fromString(path.modules().get(1))).update();
        lessons.send(HttpMethod.DELETE, "/modules/" + path.modules().get(1), Map.of(), admin)
                .andExpect(status().isNoContent());
        study.read("/level-assessments/" + id(state), student).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.paths[0].suggestedModule").isEmpty());
    }

    /** Uma trilha e se o aluno já teve contato com ela. */
    private record Known(String pathId, boolean hasExperience) {
    }

    private ResultActions start(Known... paths) throws Exception {
        return study.send(HttpMethod.POST, "/me/level-assessments", Map.of("paths", List.of(paths)), student);
    }

    private ResultActions send(String action, String state, Object body) throws Exception {
        return study.send(HttpMethod.POST, "/level-assessments/" + id(state) + action, body, student);
    }

    private ResultActions answer(String state, Object answer) throws Exception {
        return send("/answers", state, body(question(state), answer));
    }

    private ResultActions accept(String state, List<Object> startPoints) throws Exception {
        return send("/acceptance", state, Map.of("startPoints", startPoints));
    }

    private static Map<String, Object> body(String question, Object answer) {
        Map<String, Object> body = new HashMap<>();
        body.put("questionId", question);
        body.put("answer", answer);
        return body;
    }

    private static Map<String, Object> point(Path path, int module) {
        return Map.of("pathId", path.id(), "moduleId", path.modules().get(module));
    }

    private static String id(String state) {
        return JsonPath.read(state, "$.id");
    }

    private static String question(String state) {
        return JsonPath.read(state, "$.nextQuestion.id");
    }

    private String moduleOf(String question) {
        return jdbc.sql("SELECT module_id FROM level_assessment_answers WHERE question_id = ?")
                .param(UUID.fromString(question)).query(String.class).single();
    }
}
