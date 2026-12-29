package br.com.devquest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** O que o aluno faz para estudar, pelos endpoints. */
@Component
public class StudyFlow {

    private final MockMvc mvc;
    private final AccountFlow accounts;
    private final LessonFlow lessons;
    private final JdbcClient jdbc;

    StudyFlow(MockMvc mvc, AccountFlow accounts, LessonFlow lessons, JdbcClient jdbc) {
        this.mvc = mvc;
        this.accounts = accounts;
        this.lessons = lessons;
        this.jdbc = jdbc;
    }

    /** Uma trilha no ar, com as lições em ordem. */
    public record Path(String id, String slug, String unit, List<String> lessons) {
    }

    /** Cada lição recebe as mesmas questões. */
    public Path path(Cookie admin, List<Object> questions, String... titles) throws Exception {
        String path = lessons.path(admin);
        String unit = lessons.unitIn(path, admin);
        List<String> ids = new ArrayList<>();
        for (String title : titles) {
            ids.add(lessons.publishedLesson(unit, title, questions, admin).id());
        }
        return new Path(path, lessons.publishPath(path, admin), unit, ids);
    }

    public Cookie student() throws Exception {
        return accounts.session(accounts.registerActive());
    }

    public ResultActions send(HttpMethod method, String path, Object body, Cookie user) throws Exception {
        return accounts.send(method, "/api/v1" + path, body, user);
    }

    public ResultActions read(String path, Cookie... user) throws Exception {
        return mvc.perform(user.length == 0 ? get("/api/v1" + path) : get("/api/v1" + path).cookie(user));
    }

    public ResultActions enroll(String path, Cookie user) throws Exception {
        return send(HttpMethod.PUT, "/me/enrollments/" + path, Map.of(), user);
    }

    public ResultActions open(String lesson, Cookie user) throws Exception {
        return send(HttpMethod.POST, "/lessons/" + lesson + "/sessions", Map.of(), user);
    }

    public String openedSession(String lesson, Cookie user) throws Exception {
        return JsonPath.read(LessonFlow.body(open(lesson, user).andExpect(status().isCreated())), "$.id");
    }

    /** Concluir chega na parte 7; até lá, os testes escrevem direto no banco. */
    public void complete(String session) {
        jdbc.sql("UPDATE lesson_sessions SET completed_at = now(), score = 80 WHERE id = ?")
                .param(UUID.fromString(session)).update();
    }

    public void study(String lesson, Cookie user) throws Exception {
        complete(openedSession(lesson, user));
    }
}
