package br.com.devquest.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/** Cada teste cria as próprias áreas e trilhas, com endereços únicos, e olha só para elas. */
@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class})
class CatalogTest {

    private static final String ADMIN = "/api/v1/admin";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow flow;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private JdbcClient jdbc;

    private Cookie admin;

    @BeforeEach
    void entraComoAdministrador() throws Exception {
        admin = flow.staffSession("ADMIN");
    }

    @Test
    void montaATrilhaEReordenaAteEntreModulos() throws Exception {
        String path = path(area("PUBLISHED"), "Lógica");
        String first = module(path, "Primeiros passos");
        String second = module(path, "Decisões");
        String a = unit(first, "Variáveis");
        String b = unit(first, "Contas");
        String c = unit(second, "Se e senão");

        put("/learning-paths/" + path + "/structure", structure(
                Map.of("id", second, "units", List.of(unitOrder(b), unitOrder(c))),
                Map.of("id", first, "units", List.of(unitOrder(a)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modules[*].title", contains("Decisões", "Primeiros passos")))
                .andExpect(jsonPath("$.modules[0].units[*].title", contains("Contas", "Se e senão")))
                .andExpect(jsonPath("$.modules[1].units[*].title", contains("Variáveis")))
                .andExpect(jsonPath("$.modules[0].units[0].lessons").isEmpty());

        send(HttpMethod.PATCH, "/modules/" + first, Map.of("title", " Começo ")).andExpect(status().isNoContent());
        send(HttpMethod.PATCH, "/units/" + a, Map.of("title", "Nomes")).andExpect(status().isNoContent());
        module(path, "Último");
        read("/learning-paths/" + path)
                .andExpect(jsonPath("$.modules[*].title", contains("Decisões", "Começo", "Último")))
                .andExpect(jsonPath("$.modules[1].units[0].title").value("Nomes"));
    }

    @Test
    void recusaOrdemQueNaoTemExatamenteOsItensDaTrilha() throws Exception {
        String area = area("PUBLISHED");
        String path = path(area, "Lógica");
        String module = module(path, "Um");
        String unit = unit(module, "Unidade");
        String foreign = module(path(area, "Outra"), "De outra trilha");

        for (Object order : List.of(
                structure(),
                structure(Map.of("id", module, "units", List.of())),
                structure(Map.of("id", module, "units", List.of(unitOrder(unit), unitOrder(unit)))),
                structure(Map.of("id", module, "units", List.of(unitOrder(unit))),
                        Map.of("id", foreign, "units", List.of())),
                structure(Map.of("id", module, "units",
                        List.of(Map.of("id", unit, "lessonIds", List.of(UUID.randomUUID()))))))) {
            put("/learning-paths/" + path + "/structure", order)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("STRUCTURE_MISMATCH"));
        }
        read("/learning-paths/" + path).andExpect(jsonPath("$.modules[0].units[0].title").value("Unidade"));
    }

    @Test
    void soApagaModuloVazio() throws Exception {
        String module = module(path(area("DRAFT"), "Lógica"), "Um");
        String unit = unit(module, "Unidade");

        send(HttpMethod.DELETE, "/modules/" + module, Map.of())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_EMPTY"));
        send(HttpMethod.DELETE, "/units/" + unit, Map.of()).andExpect(status().isNoContent());
        send(HttpMethod.DELETE, "/modules/" + module, Map.of()).andExpect(status().isNoContent());
        send(HttpMethod.DELETE, "/modules/" + module, Map.of()).andExpect(status().isNotFound());
    }

    @Test
    void recusaCicloDePreRequisitosDiretoOuIndireto() throws Exception {
        String area = area("PUBLISHED");
        String a = path(area, "A");
        String b = path(area, "B", a);
        String c = path(area, "C", b);

        for (String prerequisite : List.of(a, b, c)) {
            put("/learning-paths/" + a, pathInput(area, "A", prerequisite))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("PREREQUISITE_CYCLE"));
        }
        read("/learning-paths/" + a).andExpect(jsonPath("$.prerequisitePathIds").isEmpty());
        put("/learning-paths/" + c, pathInput(area, "C", a, b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.prerequisitePathIds", contains(a, b)));
        put("/learning-paths/" + c, pathInput(area, "C", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PATH_NOT_FOUND"));
    }

    @Test
    void visitanteSoVeOQueEstaPublicado() throws Exception {
        String area = area("PUBLISHED");
        String hiddenArea = area("DRAFT");
        String draft = path(area, "Rascunho");
        String visible = path(area, "Visível", draft);
        String inHiddenArea = path(hiddenArea, "Em área escondida");
        unit(module(visible, "Módulo"), "Unidade");
        publish(visible);
        publish(inHiddenArea);

        mvc.perform(get("/api/v1/learning-paths").param("areaId", area)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(visible)))
                .andExpect(jsonPath("$.items[0].lessonCount").value(1))
                .andExpect(jsonPath("$.items[0].enrollment").isEmpty())
                .andExpect(jsonPath("$.page.totalItems").value(1));
        mvc.perform(get("/api/v1/learning-paths").param("areaId", hiddenArea))
                .andExpect(jsonPath("$.items").isEmpty());
        assertThat(areaIds()).contains(area).doesNotContain(hiddenArea);

        mvc.perform(get("/api/v1/learning-paths/" + slug(visible))).andExpect(status().isOk())
                .andExpect(jsonPath("$.path.title").value("Visível"))
                .andExpect(jsonPath("$.prerequisites").isEmpty())
                .andExpect(jsonPath("$.modules[0].units[0].title").value("Unidade"));
        mvc.perform(get("/api/v1/learning-paths/" + slug(draft))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/learning-paths/" + slug(inHiddenArea))).andExpect(status().isNotFound());

        publish(draft);
        mvc.perform(get("/api/v1/learning-paths/" + slug(visible)))
                .andExpect(jsonPath("$.prerequisites[0].title").value("Rascunho"))
                .andExpect(jsonPath("$.prerequisites[0].met").value(false));
        put("/learning-paths/" + visible + "/status", Map.of("status", "ARCHIVED")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/learning-paths/" + slug(visible))).andExpect(status().isNotFound());
    }

    @Test
    void filtraBuscaSemAcentoEPagina() throws Exception {
        String area = area("PUBLISHED");
        for (String title : List.of("LÓGICA de programação", "100% prático", "Git")) {
            publish(path(area, title));
        }

        search(area, "logica").andExpect(jsonPath("$.items[*].title", contains("LÓGICA de programação")));
        search(area, "PROGRAMAÇÃO").andExpect(jsonPath("$.items.length()").value(1));
        search(area, "%").andExpect(jsonPath("$.items[*].title", contains("100% prático")));
        search(area, "_").andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/v1/learning-paths").param("areaId", area).param("difficulty", "ADVANCED"))
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/v1/learning-paths").param("areaId", area).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.items[*].title", contains("Git")))
                .andExpect(jsonPath("$.page.totalItems").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));
        for (String bad : List.of("size=0", "size=101", "page=-1", "difficulty=FACIL", "areaId=x")) {
            mvc.perform(get("/api/v1/learning-paths?" + bad)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void jornadaMostraAsTrilhasPublicadasNaOrdemEscolhida() throws Exception {
        String area = area("PUBLISHED");
        String first = path(area, "Primeira");
        String second = path(area, "Segunda");
        String draft = path(area, "Rascunho");
        String slug = newSlug();
        Map<String, Object> input = new HashMap<>(Map.of("slug", slug, "title", "Do zero", "description", "",
                "status", "PUBLISHED", "pathIds", List.of(second, draft, first)));
        String id = id(send(HttpMethod.POST, "/journeys", input).andExpect(status().isCreated()));

        // Sem nenhuma trilha publicada, a jornada ainda não aparece.
        mvc.perform(get("/api/v1/journeys/" + slug)).andExpect(status().isNotFound());
        publish(first);
        publish(second);
        mvc.perform(get("/api/v1/journeys/" + slug)).andExpect(status().isOk())
                .andExpect(jsonPath("$.journey.pathCount").value(2))
                .andExpect(jsonPath("$.journey.estimatedMinutes").value(10))
                .andExpect(jsonPath("$.paths[*].title", contains("Segunda", "Primeira")));

        input.put("pathIds", List.of(first, second));
        put("/journeys/" + id, input).andExpect(status().isOk());
        mvc.perform(get("/api/v1/journeys/" + slug))
                .andExpect(jsonPath("$.paths[*].title", contains("Primeira", "Segunda")));

        input.put("pathIds", List.of(first, first));
        put("/journeys/" + id, input).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PATH_REPEATED"));
        input.put("pathIds", List.of());
        put("/journeys/" + id, input).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("pathIds"));
    }

    @Test
    void enderecoRepetidoERecusadoECampoInvalidoDizQualFoi() throws Exception {
        String slug = newSlug();
        Map<String, Object> input = new HashMap<>(
                Map.of("slug", slug, "title", "Programação", "status", "DRAFT"));
        send(HttpMethod.POST, "/areas", input).andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(""));
        send(HttpMethod.POST, "/areas", input).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_TAKEN"));
        put("/areas/" + area("DRAFT"), input).andExpect(status().isConflict());
        put("/areas/" + UUID.randomUUID(), Map.of("slug", newSlug(), "title", "X", "status", "DRAFT"))
                .andExpect(status().isNotFound());

        for (Map.Entry<String, String> bad : Map.of("slug", "Com Espaço", "title", "  ").entrySet()) {
            Map<String, Object> body = new HashMap<>(input);
            body.put(bad.getKey(), bad.getValue());
            send(HttpMethod.POST, "/areas", body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value(bad.getKey()));
        }
    }

    /** O administrador pode tudo, e os outros testes já passam por ele. */
    @ParameterizedTest
    @CsvSource({"CONTENT_EDITOR, 200, 201, 403", "CONTENT_REVIEWER, 200, 403, 403", "STUDENT, 403, 403, 403"})
    void cadaPapelTemOProprioAcesso(String role, int read, int write, int publish) throws Exception {
        String area = area("PUBLISHED");
        String path = path(area, "Trilha");
        String module = module(path, "Módulo");
        Cookie user = role.equals("STUDENT") ? flow.session(flow.registerActive()) : flow.staffSession(role);

        for (String list : List.of("/areas", "/journeys", "/learning-paths", "/learning-paths/" + path)) {
            mvc.perform(get(ADMIN + list).cookie(user)).andExpect(status().is(read));
        }
        flow.send(HttpMethod.POST, ADMIN + "/learning-paths", pathInput(area, "Nova"), user)
                .andExpect(status().is(write));
        flow.send(HttpMethod.POST, ADMIN + "/areas",
                Map.of("slug", newSlug(), "title", "Nova", "status", "DRAFT"), user).andExpect(status().is(write));
        flow.send(HttpMethod.POST, ADMIN + "/modules/" + module + "/units", Map.of("title", "Nova"), user)
                .andExpect(status().is(write));
        lessons.publishedLesson(lessons.unitIn(path, admin), "Lição", 5, admin);
        flow.send(HttpMethod.PUT, ADMIN + "/learning-paths/" + path + "/status", Map.of("status", "PUBLISHED"), user)
                .andExpect(status().is(publish));
    }

    @Test
    void semContaOPainelPedeLogin() throws Exception {
        mvc.perform(get(ADMIN + "/areas")).andExpect(status().isUnauthorized());
        flow.send(HttpMethod.POST, "/api/v1/learning-paths", Map.of()).andExpect(status().isUnauthorized());
    }

    private ResultActions search(String area, String q) throws Exception {
        return mvc.perform(get("/api/v1/learning-paths").param("areaId", area).param("q", q))
                .andExpect(status().isOk());
    }

    private List<String> areaIds() throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/learning-areas")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$[*].id");
    }

    private String area(String status) throws Exception {
        return id(send(HttpMethod.POST, "/areas",
                Map.of("slug", newSlug(), "title", "Área", "description", "", "status", status)));
    }

    private String path(String area, String title, String... prerequisites) throws Exception {
        return id(send(HttpMethod.POST, "/learning-paths", pathInput(area, title, prerequisites))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT")));
    }

    private String module(String path, String title) throws Exception {
        return id(send(HttpMethod.POST, "/learning-paths/" + path + "/modules", Map.of("title", title))
                .andExpect(status().isCreated()));
    }

    private String unit(String module, String title) throws Exception {
        return id(send(HttpMethod.POST, "/modules/" + module + "/units", Map.of("title", title))
                .andExpect(status().isCreated()));
    }

    /** Uma trilha só vai ao ar com uma lição publicada, que fica em um módulo próprio, no fim. */
    private void publish(String path) throws Exception {
        lessons.publishedLesson(lessons.unitIn(path, admin), "Lição", 5, admin);
        put("/learning-paths/" + path + "/status", Map.of("status", "PUBLISHED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    private String slug(String path) {
        return jdbc.sql("SELECT slug FROM learning_paths WHERE id = CAST(? AS uuid)").param(path)
                .query(String.class).single();
    }

    private ResultActions read(String path) throws Exception {
        return mvc.perform(get(ADMIN + path).cookie(admin)).andExpect(status().isOk());
    }

    private ResultActions put(String path, Object body) throws Exception {
        return send(HttpMethod.PUT, path, body);
    }

    private ResultActions send(HttpMethod method, String path, Object body) throws Exception {
        return flow.send(method, ADMIN + path, body, admin);
    }

    private static Map<String, Object> pathInput(String area, String title, String... prerequisites) {
        return Map.of("areaId", area, "slug", newSlug(), "title", title, "description", "",
                "difficulty", "BEGINNER", "prerequisitePathIds", List.of(prerequisites));
    }

    private static Map<String, Object> structure(Object... modules) {
        return Map.of("modules", List.of(modules));
    }

    private static Map<String, Object> unitOrder(String id) {
        return Map.of("id", id, "lessonIds", List.of());
    }

    private static String newSlug() {
        return "teste-" + UUID.randomUUID();
    }

    private static String id(ResultActions response) throws Exception {
        return JsonPath.read(response.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
