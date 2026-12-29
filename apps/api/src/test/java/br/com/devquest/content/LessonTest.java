package br.com.devquest.content;

import static br.com.devquest.content.LessonFlow.input;
import static br.com.devquest.content.LessonFlow.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class})
class LessonTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private JdbcClient jdbc;

    private Cookie admin;
    private String path;
    private String unit;

    @BeforeEach
    void preparaUmaTrilha() throws Exception {
        admin = accounts.staffSession("ADMIN");
        path = lessons.path(admin);
        unit = lessons.unitIn(path, admin);
    }

    @Test
    void guardaTodosOsTiposDeBlocoEAsReferencias() throws Exception {
        Lesson lesson = lessons.lesson(unit, " Variáveis ", admin);
        Map<String, Object> input = input(0, "Variáveis",
                text("Uma *caixa* com nome."),
                Map.of("type", "CODE", "language", "java", "code", "int x = 1;\n", "caption", "Exemplo"),
                Map.of("type", "CALLOUT", "tone", "TIP", "markdown", "Use nomes claros."));
        input.put("references", List.of(Map.of("title", "Livro", "url", "https://exemplo.com/livro")));
        lessons.save(lesson.version(), input, admin).andExpect(status().isOk());

        read(lesson.version())
                .andExpect(jsonPath("$.lockVersion").value(1))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.pathId").value(path))
                .andExpect(jsonPath("$.lesson.title").value("Variáveis"))
                .andExpect(jsonPath("$.authorName").value("Ana Souza"))
                .andExpect(jsonPath("$.content[*].type", contains("TEXT", "CODE", "CALLOUT")))
                .andExpect(jsonPath("$.content[1].code").value("int x = 1;\n"))
                .andExpect(jsonPath("$.content[2].tone").value("TIP"))
                .andExpect(jsonPath("$.references[0].url").value("https://exemplo.com/livro"))
                .andExpect(jsonPath("$.publishedAt").isEmpty());
    }

    @Test
    void campoInvalidoDizEmQueBlocoEsta() throws Exception {
        String version = lessons.lesson(unit, "Lição", admin).version();
        Map<String, Object> bad = input(0, "Lição", text("ok"), text("<b>oi</b>"),
                Map.of("type", "IMAGE", "assetId", ""), Map.of("type", "CODE", "language", "C D", "code", ""));
        bad.put("references", List.of(Map.of("title", "x", "url", "javascript:alert(1)")));
        bad.put("estimatedMinutes", 61);
        lessons.save(version, bad, admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("content[1].markdown",
                        "content[2].assetId", "content[3].language", "references[0].url", "estimatedMinutes")));
        lessons.save(version, input(0, "Lição", Map.of("type", "VIDEO")), admin).andExpect(status().isBadRequest());
        lessons.save(version, input(0, "Lição", Map.of("type", "IMAGE", "assetId", UUID.randomUUID())), admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("content[0].assetId"));
    }

    @Test
    void rascunhoIncompletoSalvaMasNaoVaiParaRevisao() throws Exception {
        String version = lessons.lesson(unit, "Lição", admin).version();
        Map<String, Object> input = input(0, "Lição", text("ok"), text(" "));
        input.put("objective", "");
        input.put("references", List.of(Map.of("title", "", "url", "")));
        lessons.save(version, input, admin).andExpect(status().isOk());

        submit(version).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VERSION_INCOMPLETE"))
                .andExpect(jsonPath("$.errors[*].field", contains("objective", "content[1].markdown",
                        "references[0].title", "references[0].url")));
        submit(lessons.lesson(unit, "Vazia", admin).version())
                .andExpect(jsonPath("$.errors[*].field", contains("objective", "content")));
    }

    @Test
    void salvarPorCimaDeEdicaoMaisNovaERecusado() throws Exception {
        String version = lessons.lesson(unit, "Lição", admin).version();
        lessons.save(version, input(0, "Primeira"), admin).andExpect(status().isOk());
        lessons.save(version, input(0, "Atrasada"), admin).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));
        read(version).andExpect(jsonPath("$.title").value("Primeira"));
    }

    @Test
    void duasPessoasSalvandoAoMesmoTempoSoUmaConsegue() throws Exception {
        String version = lessons.lesson(unit, "Lição", admin).version();
        Cookie editor = accounts.staffSession("CONTENT_EDITOR");
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 5; round++) {
                int lock = round;
                List<Callable<Integer>> saves = List.of(admin, editor).stream()
                        .<Callable<Integer>>map(user -> () -> lessons.save(version, input(lock, "Lição"), user)
                                .andReturn().getResponse().getStatus())
                        .toList();
                List<Integer> results = new java.util.ArrayList<>();
                for (Future<Integer> result : pool.invokeAll(saves)) {
                    results.add(result.get());
                }
                assertThat(results).containsExactlyInAnyOrder(200, 409);
            }
        }
    }

    @Test
    void passaPelasDuasRevisoesEVoltaComComentario() throws Exception {
        String version = lessons.lesson(unit, "Lição", admin).version();
        lessons.save(version, input(0, "Lição"), admin).andExpect(status().isOk());
        review(version, "APPROVED", "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_IN_REVIEW"));
        publication(version).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_APPROVED"));

        submit(version).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("TECHNICAL_REVIEW"));
        submit(version).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_FROZEN"));
        lessons.save(version, input(1, "Outra"), admin).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_FROZEN"));
        assertThat(queue()).contains(version);

        review(version, "CHANGES_REQUESTED", "  ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("comment"));
        review(version, "CHANGES_REQUESTED", "Falta um exemplo.").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.reviews[0].stage").value("TECHNICAL"))
                .andExpect(jsonPath("$.reviews[0].comment").value("Falta um exemplo."));
        assertThat(queue()).doesNotContain(version);

        lessons.approve(version, admin);
        read(version).andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviews[*].stage", contains("PEDAGOGICAL", "TECHNICAL", "TECHNICAL")));
        assertThat(queue()).contains(version);
        review(version, "APPROVED", "").andExpect(status().isConflict());
        review(version, "CHANGES_REQUESTED", "Achei um erro.").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.reviews[0].stage").value("PUBLICATION"));
    }

    @Test
    void publicarTrocaAVersaoAnteriorQueNaoMudaMais() throws Exception {
        Lesson lesson = lessons.publishedLesson(unit, "Versão um", 5, admin);
        String second = JsonPath.read(LessonFlow.body(lessons.post("/lessons/" + lesson.id() + "/versions", Map.of(),
                admin).andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.content[0].markdown").value("Olá, **mundo**."))), "$.id");
        lessons.post("/lessons/" + lesson.id() + "/versions", Map.of(), admin).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPEN_VERSION_EXISTS"));
        lessons.save(second, input(0, "Versão dois"), admin).andExpect(status().isOk());

        read(lesson.version()).andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.title").value("Versão um"))
                .andExpect(jsonPath("$.lesson.versions[*].status", contains("DRAFT", "PUBLISHED")));
        lessons.publish(second, admin);
        read(lesson.version()).andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.title").value("Versão um"));

        // Nem um acesso direto ao banco muda o que já foi ao ar.
        for (String change : List.of("title = 'x'", "content = '[]'", "status = 'DRAFT'")) {
            assertThatThrownBy(() -> jdbc.sql("UPDATE lesson_versions SET " + change + " WHERE id = CAST(? AS uuid)")
                    .param(second).update()).isInstanceOf(Exception.class);
        }
        assertThat(jdbc.sql("SELECT action FROM audit_logs WHERE target_id = CAST(? AS uuid) ORDER BY created_at")
                .param(second).query(String.class).list())
                .contains("LESSON_VERSION_CREATED", "LESSON_DRAFT_SAVED", "LESSON_SUBMITTED",
                        "LESSON_REVIEW_APPROVED", "LESSON_PUBLISHED");
    }

    @Test
    void visitanteVeSoAsLicoesNoArEATrilhaExigeUma() throws Exception {
        lessons.lesson(unit, "Rascunho", admin);
        publishPath().andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PATH_WITHOUT_PUBLISHED_LESSON"));
        Lesson first = lessons.publishedLesson(unit, "Primeira", 5, admin);
        lessons.publishedLesson(unit, "Segunda", 10, admin);
        publishPath().andExpect(status().isOk());

        String slug = jdbc.sql("SELECT slug FROM learning_paths WHERE id = CAST(? AS uuid)").param(path)
                .query(String.class).single();
        mvc.perform(get("/api/v1/learning-paths/" + slug)).andExpect(status().isOk())
                .andExpect(jsonPath("$.path.lessonCount").value(2))
                .andExpect(jsonPath("$.path.estimatedMinutes").value(15))
                .andExpect(jsonPath("$.modules[0].units[0].lessons[*].title", contains("Primeira", "Segunda")))
                .andExpect(jsonPath("$.modules[0].units[0].lessons[*].state", contains("AVAILABLE", "LOCKED")));

        lessons.post("/lessons/" + first.id() + "/archive", Map.of(), admin).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/learning-paths/" + slug))
                .andExpect(jsonPath("$.path.lessonCount").value(1))
                .andExpect(jsonPath("$.modules[0].units[0].lessons[*].state", contains("AVAILABLE")));
        read(first.version()).andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.lesson.archived").value(true));

        // Uma versão nova publicada traz a lição de volta.
        String back = JsonPath.read(LessonFlow.body(lessons.post("/lessons/" + first.id() + "/versions", Map.of(),
                admin).andExpect(status().isCreated())), "$.id");
        lessons.publish(back, admin);
        read(back).andExpect(jsonPath("$.lesson.archived").value(false));
        mvc.perform(get("/api/v1/learning-paths/" + slug)).andExpect(jsonPath("$.path.lessonCount").value(2));
    }

    @Test
    void preRequisitoPodeSerDeOutraTrilhaMasNuncaFechaCirculo() throws Exception {
        String a = lessons.lesson(unit, "A", admin).id();
        String b = lessons.lesson(unit, "B", admin).id();
        String otherPath = lessons.path(admin);
        String otherUnit = lessons.unitIn(otherPath, admin);
        String x = lessons.lesson(otherUnit, "X", admin).id();
        String y = lessons.lesson(otherUnit, "Y", admin).id();

        prerequisites(b, y).andExpect(status().isOk()).andExpect(jsonPath("$.prerequisiteLessonIds", contains(y)));
        // X vem antes de Y, que B exige: X não pode exigir B.
        prerequisites(x, b).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PREREQUISITE_CYCLE"));
        prerequisites(x, a).andExpect(status().isOk());
        prerequisites(a, a).andExpect(status().isUnprocessableContent());
        // A vem antes de B na mesma trilha.
        prerequisites(a, b).andExpect(status().isUnprocessableContent());
        prerequisites(a, UUID.randomUUID().toString()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LESSON_NOT_FOUND"));

        // Pôr B antes de A também trancaria: A depende de B, que depende de Y, X e A.
        reorder(b, a).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PREREQUISITE_CYCLE"));
        prerequisites(x).andExpect(status().isOk());
        reorder(b, a).andExpect(status().isOk())
                .andExpect(jsonPath("$.modules[0].units[0].lessons[*].title", contains("B", "A")));
        reorder(b).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STRUCTURE_MISMATCH"));
        reorder(b, x).andExpect(status().isConflict());
    }

    @Test
    void soApagaOQueNuncaSaiuDoRascunho() throws Exception {
        Lesson lesson = lessons.lesson(unit, "Lição", admin);
        String next = lessons.lesson(unit, "Próxima", admin).id();
        prerequisites(next, lesson.id()).andExpect(status().isOk());
        delete("/lessons/" + lesson.id()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LESSON_REQUIRED"));
        delete("/lessons/" + next).andExpect(status().isNoContent());
        delete("/units/" + unit).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_EMPTY"));

        lessons.save(lesson.version(), input(0, "Lição"), admin).andExpect(status().isOk());
        submit(lesson.version()).andExpect(status().isOk());
        review(lesson.version(), "CHANGES_REQUESTED", "Ajuste.").andExpect(status().isOk());
        delete("/lessons/" + lesson.id()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LESSON_HAS_HISTORY"));

        String fresh = lessons.lesson(unit, "Nova", admin).id();
        delete("/lessons/" + fresh).andExpect(status().isNoContent());
        delete("/lessons/" + fresh).andExpect(status().isNotFound());
    }

    /** O administrador pode tudo, e os outros testes já passam por ele. */
    @ParameterizedTest
    @CsvSource({"CONTENT_EDITOR, 200, 201, 403, 403", "CONTENT_REVIEWER, 200, 403, 200, 403",
            "STUDENT, 403, 403, 403, 403"})
    void cadaPapelTemOProprioAcesso(String role, int read, int write, int review, int publish) throws Exception {
        Lesson lesson = lessons.lesson(unit, "Lição", admin);
        lessons.save(lesson.version(), input(0, "Lição"), admin).andExpect(status().isOk());
        submit(lesson.version()).andExpect(status().isOk());
        Cookie user = role.equals("STUDENT")
                ? accounts.session(accounts.registerActive()) : accounts.staffSession(role);
        String version = "/lesson-versions/" + lesson.version();

        for (String page : List.of(version, "/review-queue")) {
            mvc.perform(get(LessonFlow.ADMIN + page).cookie(user)).andExpect(status().is(read));
        }
        lessons.post("/units/" + unit + "/lessons", Map.of("title", "Nova"), user).andExpect(status().is(write));
        lessons.post(version + "/reviews", Map.of("decision", "APPROVED"), user).andExpect(status().is(review));
        if (review == 403) {
            review(lesson.version(), "APPROVED", "").andExpect(status().isOk());
        }
        review(lesson.version(), "APPROVED", "").andExpect(status().isOk());
        // Aprovada: só o administrador devolve, publica ou arquiva.
        lessons.post(version + "/reviews", Map.of("decision", "CHANGES_REQUESTED", "comment", "x"), user)
                .andExpect(status().is(publish));
        lessons.post(version + "/publication", Map.of(), user).andExpect(status().is(publish));
        lessons.post("/lessons/" + lesson.id() + "/archive", Map.of(), user).andExpect(status().is(publish));
    }

    private ResultActions read(String version) throws Exception {
        return mvc.perform(get(LessonFlow.ADMIN + "/lesson-versions/" + version).cookie(admin))
                .andExpect(status().isOk());
    }

    private List<String> queue() throws Exception {
        return JsonPath.read(LessonFlow.body(mvc.perform(get(LessonFlow.ADMIN + "/review-queue").cookie(admin))
                .andExpect(status().isOk())), "$[*].id");
    }

    private ResultActions submit(String version) throws Exception {
        return lessons.post("/lesson-versions/" + version + "/submission", Map.of(), admin);
    }

    private ResultActions review(String version, String decision, String comment) throws Exception {
        return lessons.post("/lesson-versions/" + version + "/reviews",
                new HashMap<>(Map.of("decision", decision, "comment", comment)), admin);
    }

    private ResultActions publication(String version) throws Exception {
        return lessons.post("/lesson-versions/" + version + "/publication", Map.of(), admin);
    }

    private ResultActions publishPath() throws Exception {
        return lessons.send(HttpMethod.PUT, "/learning-paths/" + path + "/status", Map.of("status", "PUBLISHED"),
                admin);
    }

    private ResultActions prerequisites(String lesson, String... needed) throws Exception {
        return lessons.send(HttpMethod.PUT, "/lessons/" + lesson + "/prerequisites",
                Map.of("prerequisiteLessonIds", List.of(needed)), admin);
    }

    private ResultActions reorder(String... order) throws Exception {
        String module = jdbc.sql("SELECT module_id FROM units WHERE id = CAST(? AS uuid)").param(unit)
                .query(String.class).single();
        return lessons.send(HttpMethod.PUT, "/learning-paths/" + path + "/structure", Map.of("modules", List.of(
                Map.of("id", module, "units", List.of(Map.of("id", unit, "lessonIds", List.of(order)))))), admin);
    }

    private ResultActions delete(String target) throws Exception {
        return lessons.send(HttpMethod.DELETE, target, Map.of(), admin);
    }
}
