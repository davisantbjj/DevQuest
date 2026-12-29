package br.com.devquest.content;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.ResultActions;

/** Monta trilhas e leva lições até o ar pelos endpoints do painel. */
@Component
public class LessonFlow {

    static final String ADMIN = "/api/v1/admin";

    private final AccountFlow flow;

    LessonFlow(AccountFlow flow) {
        this.flow = flow;
    }

    /** Código da lição e da primeira versão dela. */
    public record Lesson(String id, String version) {
    }

    public ResultActions send(HttpMethod method, String path, Object body, Cookie user) throws Exception {
        return flow.send(method, ADMIN + path, body, user);
    }

    public ResultActions post(String path, Object body, Cookie user) throws Exception {
        return send(HttpMethod.POST, path, body, user);
    }

    public String path(Cookie user) throws Exception {
        String area = created("/areas", Map.of("slug", newSlug(), "title", "Área", "status", "PUBLISHED"), user);
        return created("/learning-paths", Map.of("areaId", area, "slug", newSlug(), "title", "Trilha",
                "difficulty", "BEGINNER", "prerequisitePathIds", List.of()), user);
    }

    public String unitIn(String path, Cookie user) throws Exception {
        String module = created("/learning-paths/" + path + "/modules", Map.of("title", "Módulo"), user);
        return created("/modules/" + module + "/units", Map.of("title", "Unidade"), user);
    }

    public Lesson lesson(String unit, String title, Cookie user) throws Exception {
        String body = body(post("/units/" + unit + "/lessons", Map.of("title", title), user)
                .andExpect(status().isCreated()));
        return new Lesson(JsonPath.read(body, "$.id"), JsonPath.read(body, "$.versions[0].id"));
    }

    /** Só o administrador pode percorrer o caminho todo sozinho. */
    public void publish(String version, Cookie admin) throws Exception {
        approve(version, admin);
        post("/lesson-versions/" + version + "/publication", Map.of(), admin).andExpect(status().isOk());
    }

    public void approve(String version, Cookie admin) throws Exception {
        post("/lesson-versions/" + version + "/submission", Map.of(), admin).andExpect(status().isOk());
        for (int stage = 0; stage < 2; stage++) {
            post("/lesson-versions/" + version + "/reviews", Map.of("decision", "APPROVED"), admin)
                    .andExpect(status().isOk());
        }
    }

    public ResultActions save(String version, Map<String, Object> input, Cookie user) throws Exception {
        return send(HttpMethod.PUT, "/lesson-versions/" + version, input, user);
    }

    public Lesson publishedLesson(String unit, String title, int minutes, Cookie admin) throws Exception {
        Lesson lesson = lesson(unit, title, admin);
        Map<String, Object> input = input(0, title);
        input.put("estimatedMinutes", minutes);
        save(lesson.version(), input, admin).andExpect(status().isOk());
        publish(lesson.version(), admin);
        return lesson;
    }

    /** Põe a trilha no ar e devolve o endereço dela. */
    public String publishPath(String path, Cookie admin) throws Exception {
        return JsonPath.read(body(send(HttpMethod.PUT, "/learning-paths/" + path + "/status",
                Map.of("status", "PUBLISHED"), admin).andExpect(status().isOk())), "$.slug");
    }

    public Lesson publishedLesson(String unit, String title, List<Object> questions, Cookie admin) throws Exception {
        Lesson lesson = lesson(unit, title, admin);
        Map<String, Object> input = input(0, title);
        input.put("questions", questions);
        save(lesson.version(), input, admin).andExpect(status().isOk());
        publish(lesson.version(), admin);
        return lesson;
    }

    /** Um rascunho completo, pronto para enviar para revisão. */
    public static Map<String, Object> input(int lockVersion, String title, Object... blocks) {
        return new HashMap<>(Map.of("lockVersion", lockVersion, "title", title, "objective", "Aprender",
                "estimatedMinutes", 5, "xpReward", 20,
                "content", blocks.length == 0 ? List.of(text("Olá, **mundo**.")) : List.of(blocks),
                "references", List.of(), "questions", List.of()));
    }

    public static Map<String, Object> text(String markdown) {
        return Map.of("type", "TEXT", "markdown", markdown);
    }

    public static String newSlug() {
        return "teste-" + UUID.randomUUID();
    }

    public static String body(ResultActions response) throws Exception {
        return response.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String created(String path, Object body, Cookie user) throws Exception {
        return JsonPath.read(body(post(path, body, user).andExpect(status().isCreated())), "$.id");
    }
}
