package br.com.devquest.content;

import static br.com.devquest.content.LessonFlow.input;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.content.LessonFlow.Lesson;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class})
class QuestionTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private JdbcClient jdbc;

    private Cookie admin;
    private String unit;
    private Lesson lesson;

    @BeforeEach
    void preparaUmaLicao() throws Exception {
        admin = accounts.staffSession("ADMIN");
        unit = lessons.unitIn(lessons.path(admin), admin);
        lesson = lessons.lesson(unit, "Lição", admin);
    }

    @Test
    void guardaOsQuatroFormatosComGabaritoDicaEHabilidades() throws Exception {
        String b = skill("B repetição");
        String a = skill("A condição");
        Map<String, Object> single = single();
        single.put("skillIds", List.of(b, a));
        single.put("hint", "Pense no *tipo*.");
        save(0, single, multiple(), blank(), order()).andExpect(status().isOk());

        read(lesson.version())
                .andExpect(jsonPath("$.questions[*].type",
                        contains("SINGLE_CHOICE", "MULTIPLE_CHOICE", "FILL_BLANK", "ORDER_BLOCKS")))
                .andExpect(jsonPath("$.questions[0].questionKey").isNotEmpty())
                .andExpect(jsonPath("$.questions[0].skillIds", contains(a, b)))
                .andExpect(jsonPath("$.questions[0].hint").value("Pense no *tipo*."))
                .andExpect(jsonPath("$.questions[0].body.options[1].content").value("Dois"))
                .andExpect(jsonPath("$.questions[0].answerKey.correctOptionIds", contains("a")))
                .andExpect(jsonPath("$.questions[0].answerKey.feedbackByOption.b").value("Não é."))
                .andExpect(jsonPath("$.questions[1].hint").isEmpty())
                .andExpect(jsonPath("$.questions[2].body.template").value("int {{1}} = {{2}};"))
                .andExpect(jsonPath("$.questions[2].answerKey.blanks.1.accepted", contains("x", "y")))
                .andExpect(jsonPath("$.questions[2].answerKey.blanks.1.caseSensitive").value(true))
                .andExpect(jsonPath("$.questions[2].answerKey.blanks.2.caseSensitive").value(false))
                .andExpect(jsonPath("$.questions[3].body.language").value("java"))
                .andExpect(jsonPath("$.questions[3].answerKey.acceptedOrders[1]", contains("b", "a")));
        lessons.publish(lesson.version(), admin);
    }

    @Test
    void versaoNovaCopiaAsQuestoesComOMesmoCodigo() throws Exception {
        Map<String, Object> single = single();
        single.put("skillIds", List.of(skill("Laços")));
        save(0, single, order()).andExpect(status().isOk());
        lessons.publish(lesson.version(), admin);
        String before = LessonFlow.body(read(lesson.version()));

        String second = JsonPath.read(LessonFlow.body(lessons.post("/lessons/" + lesson.id() + "/versions", Map.of(),
                admin).andExpect(status().isCreated())), "$.id");
        List<Map<String, Object>> copied = JsonPath.read(LessonFlow.body(read(second)), "$.questions");
        assertThat(copied).isEqualTo(JsonPath.read(before, "$.questions"));

        // Mudar a cópia não mexe na que está no ar, e a questão continua sendo a mesma.
        Map<String, Object> changed = new HashMap<>(copied.getFirst());
        changed.put("prompt", "Outra pergunta");
        Map<String, Object> input = input(0, "Lição");
        input.put("questions", List.of(changed));
        lessons.save(second, input, admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(1))
                .andExpect(jsonPath("$.questions[0].questionKey").value(copied.getFirst().get("questionKey")));
        List<Object> untouched = JsonPath.read(LessonFlow.body(read(lesson.version())), "$.questions");
        assertThat(untouched).isEqualTo(JsonPath.read(before, "$.questions"));

        // Nem um acesso direto ao banco muda a questão que já foi ao ar.
        assertThatThrownBy(() -> jdbc.sql(
                        "UPDATE questions SET prompt = 'x' WHERE lesson_version_id = CAST(? AS uuid)")
                .param(lesson.version()).update()).isInstanceOf(Exception.class);
    }

    @Test
    void codigoDaQuestaoNaoServeParaOutraLicaoNemSeRepete() throws Exception {
        String key = UUID.randomUUID().toString();
        Map<String, Object> question = single();
        question.put("questionKey", key);
        save(0, question).andExpect(status().isOk()).andExpect(jsonPath("$.questions[0].questionKey").value(key));
        save(1, question).andExpect(status().isOk());
        save(2, single(), question, question).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions[2].questionKey"));

        lesson = lessons.lesson(unit, "Outra", admin);
        save(0, question).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions[0].questionKey"));
        // A recusa vem depois do UPDATE da versão, que precisa ser desfeito junto.
        read(lesson.version()).andExpect(jsonPath("$.lockVersion").value(0))
                .andExpect(jsonPath("$.title").value("Outra"));
    }

    @ParameterizedTest
    @MethodSource
    void gabaritoQueNaoCombinaNaoESalvo(Map<String, Object> question, String field) throws Exception {
        save(0, single(), question).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ANSWER_KEY_INVALID"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("questions[1]." + field)));
        read(lesson.version()).andExpect(jsonPath("$.lockVersion").value(0))
                .andExpect(jsonPath("$.questions.length()").value(0));
    }

    static Stream<Arguments> gabaritoQueNaoCombinaNaoESalvo() {
        String correct = "answerKey.correctOptionIds";
        return Stream.of(
                Arguments.of(with(single(), "answerKey", choiceKey("z")), correct),
                Arguments.of(with(single(), "answerKey", choiceKey("a", "b")), correct),
                Arguments.of(with(multiple(), "answerKey", choiceKey("a", "a")), correct),
                Arguments.of(with(single(), "answerKey", Map.of("correctOptionIds", List.of("a"),
                        "feedbackByOption", Map.of("z", "x"))), "answerKey.feedbackByOption"),
                Arguments.of(with(single(), "body", Map.of("options", List.of(option("a", "1"), option("a", "2")))),
                        "body.options"),
                Arguments.of(with(single(), "type", "ORDER_BLOCKS"), "type"),
                Arguments.of(with(order(), "answerKey", choiceKey("a")), "type"),
                Arguments.of(with(blank(), "body", Map.of("template", "{{1}}", "blanks",
                        List.of(Map.of("id", "1"), Map.of("id", "2")))), "body.template"),
                Arguments.of(with(blank(), "answerKey", Map.of("blanks",
                        Map.of("1", Map.of("accepted", List.of("x"))))), "answerKey.blanks"),
                Arguments.of(with(order(), "answerKey", Map.of("acceptedOrders", List.of())),
                        "answerKey.acceptedOrders"),
                Arguments.of(with(order(), "answerKey", Map.of("acceptedOrders",
                        List.of(List.of("a", "b"), List.of("a")))), "answerKey.acceptedOrders[1]"),
                Arguments.of(with(order(), "answerKey", Map.of("acceptedOrders",
                        List.of(List.of("a", "b", "b")))), "answerKey.acceptedOrders[0]"));
    }

    @Test
    void campoInvalidoDizEmQueQuestaoEsta() throws Exception {
        String longText = "x".repeat(1001);
        Map<String, Object> bad = with(single(), "body", Map.of("options",
                List.of(option("a", longText), option("b b", "Dois"))));
        bad.put("answerKey", Map.of("correctOptionIds", List.of("a"), "feedbackByOption", Map.of("a", longText)));
        bad.put("prompt", "<b>oi</b>");
        Map<String, Object> badBlank = with(blank(), "answerKey", Map.of("blanks", Map.of(
                "1", Map.of("accepted", List.of("ok", "y".repeat(201))), "2", Map.of("accepted", List.of("0")))));
        save(0, bad, badBlank).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("questions[0].prompt",
                        "questions[0].body.options[0].content", "questions[0].body.options[1].id",
                        "questions[0].answerKey.feedbackByOption[a]",
                        "questions[1].answerKey.blanks[1].accepted[1]")));
        save(0, with(single(), "skillIds", List.of(UUID.randomUUID()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions[0].skillIds"));
        save(0, with(single(), "body", Map.of())).andExpect(status().isBadRequest());
        save(0, with(single(), "type", "ESSAY")).andExpect(status().isBadRequest());
    }

    @Test
    void questaoIncompletaSalvaMasNaoVaiParaRevisao() throws Exception {
        Map<String, Object> single = with(single(), "body",
                Map.of("options", List.of(option("a", "Igual"), option("b", " Igual "), option("c", ""))));
        single.put("answerKey", choiceKey());
        single.put("explanation", " ");
        Map<String, Object> repeated = with(blank(), "body",
                Map.of("template", "{{1}} {{1}} {{2}}", "blanks", List.of(Map.of("id", "1"), Map.of("id", "2"))));
        repeated.put("answerKey", Map.of("blanks", Map.of("1", Map.of("accepted", List.of()),
                "2", Map.of("accepted", List.of("x")))));
        Map<String, Object> unmarked = with(blank(), "body", Map.of("template", "int x;", "blanks", List.of()));
        unmarked.put("answerKey", Map.of("blanks", Map.of()));
        Map<String, Object> order = with(order(), "body", Map.of("blocks", List.of(option("a", "x"))));
        order.put("answerKey", Map.of("acceptedOrders", List.of(List.of("a"))));
        order.put("prompt", "");
        Map<String, Object> same = with(order(), "body",
                Map.of("blocks", List.of(option("a", "x"), option("b", "x"))));
        save(0, single, repeated, unmarked, order, same).andExpect(status().isOk());

        lessons.post("/lesson-versions/" + lesson.version() + "/submission", Map.of(), admin)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VERSION_INCOMPLETE"))
                .andExpect(jsonPath("$.errors[*].field", contains(
                        "questions[0].body.options[2].content", "questions[0].body.options[1].content",
                        "questions[0].answerKey.correctOptionIds", "questions[0].explanation",
                        "questions[1].body.template", "questions[1].answerKey.blanks[1].accepted",
                        "questions[2].body.template", "questions[3].prompt", "questions[3].body.blocks",
                        "questions[4].body.blocks")));
    }

    @Test
    void apagarOuTrocarUmRascunhoLevaAsQuestoesJunto() throws Exception {
        Map<String, Object> question = with(single(), "skillIds", List.of(skill("Tipos")));
        save(0, question, order()).andExpect(status().isOk());
        save(1, order()).andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(1));
        lessons.send(HttpMethod.DELETE, "/lessons/" + lesson.id(), Map.of(), admin)
                .andExpect(status().isNoContent());
    }

    @Test
    void habilidadeTemCodigoUnicoEArea() throws Exception {
        Map<String, Object> input = skillInput("Laços");
        String id = JsonPath.read(LessonFlow.body(lessons.post("/skills", input, admin)
                .andExpect(status().isCreated())), "$.id");
        lessons.post("/skills", input, admin).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CODE_TAKEN"));
        lessons.send(HttpMethod.PUT, "/skills/" + skill("Outra"), input, admin).andExpect(status().isConflict());

        input.put("name", " Repetição ");
        lessons.send(HttpMethod.PUT, "/skills/" + id, input, admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Repetição"));
        lessons.send(HttpMethod.PUT, "/skills/" + UUID.randomUUID(), skillInput("X"), admin)
                .andExpect(status().isNotFound());
        lessons.post("/skills", with(skillInput("X"), "areaId", UUID.randomUUID()), admin)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AREA_NOT_FOUND"));
        for (Map.Entry<String, String> bad : Map.of("code", "Com Espaço", "name", " ").entrySet()) {
            lessons.post("/skills", with(skillInput("X"), bad.getKey(), bad.getValue()), admin)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value(bad.getKey()));
        }
        assertThat(jdbc.sql("SELECT action FROM audit_logs WHERE target_id = CAST(? AS uuid) ORDER BY created_at")
                .param(id).query(String.class).list()).containsExactly("SKILL_CREATED", "SKILL_UPDATED");
    }

    @ParameterizedTest
    @CsvSource({"CONTENT_EDITOR, 200, 201", "CONTENT_REVIEWER, 200, 403", "STUDENT, 403, 403"})
    void revisorLeAsHabilidadesESoOEditorMuda(String role, int read, int write) throws Exception {
        Cookie user = role.equals("STUDENT")
                ? accounts.session(accounts.registerActive()) : accounts.staffSession(role);
        String id = skill("Laços");
        mvc.perform(get(LessonFlow.ADMIN + "/skills").cookie(user)).andExpect(status().is(read));
        lessons.post("/skills", skillInput("Nova"), user).andExpect(status().is(write));
        lessons.send(HttpMethod.PUT, "/skills/" + id, skillInput("Mudou"), user)
                .andExpect(status().is(write == 201 ? 200 : write));
    }

    private ResultActions save(int lock, Object... questions) throws Exception {
        Map<String, Object> input = input(lock, "Lição");
        input.put("questions", List.of(questions));
        return lessons.save(lesson.version(), input, admin);
    }

    private ResultActions read(String version) throws Exception {
        return mvc.perform(get(LessonFlow.ADMIN + "/lesson-versions/" + version).cookie(admin))
                .andExpect(status().isOk());
    }

    private String skill(String name) throws Exception {
        return JsonPath.read(LessonFlow.body(lessons.post("/skills", skillInput(name), admin)
                .andExpect(status().isCreated())), "$.id");
    }

    private Map<String, Object> skillInput(String name) {
        String area = jdbc.sql("SELECT id FROM learning_areas LIMIT 1").query(String.class).single();
        return new HashMap<>(Map.of("code", LessonFlow.newSlug(), "name", name, "areaId", area));
    }

    private static Map<String, Object> single() {
        return question("SINGLE_CHOICE", Map.of("options", List.of(option("a", "Um"), option("b", "Dois"))),
                Map.of("correctOptionIds", List.of("a"), "feedbackByOption", Map.of("b", "Não é.")));
    }

    private static Map<String, Object> multiple() {
        return question("MULTIPLE_CHOICE",
                Map.of("options", List.of(option("a", "Um"), option("b", "Dois"), option("c", "Três"))),
                choiceKey("a", "c"));
    }

    private static Map<String, Object> blank() {
        return question("FILL_BLANK", Map.of("template", "int {{1}} = {{2}};", "language", "java",
                "blanks", List.of(Map.of("id", "1"), Map.of("id", "2"))),
                Map.of("blanks", Map.of("1", Map.of("accepted", List.of("x", "y")),
                        "2", Map.of("accepted", List.of("0"), "caseSensitive", false))));
    }

    private static Map<String, Object> order() {
        return question("ORDER_BLOCKS",
                Map.of("blocks", List.of(option("a", "int x;"), option("b", "int y;")), "language", "java"),
                Map.of("acceptedOrders", List.of(List.of("a", "b"), List.of("b", "a"))));
    }

    private static Map<String, Object> choiceKey(String... correct) {
        return Map.of("correctOptionIds", List.of(correct));
    }

    private static Map<String, Object> option(String id, String content) {
        return Map.of("id", id, "content", content);
    }

    private static Map<String, Object> question(String type, Object body, Object answerKey) {
        return new HashMap<>(Map.of("type", type, "prompt", "Qual?", "body", body, "answerKey", answerKey,
                "explanation", "Porque sim.", "skillIds", List.of()));
    }

    private static Map<String, Object> with(Map<String, Object> original, String field, Object value) {
        Map<String, Object> result = new HashMap<>(original);
        result.put(field, value);
        return result;
    }
}
