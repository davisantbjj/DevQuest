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
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** O que o aluno faz para estudar, pelos endpoints. */
@Component
public class StudyFlow {

    private final MockMvc mvc;
    private final AccountFlow accounts;
    private final LessonFlow lessons;

    StudyFlow(MockMvc mvc, AccountFlow accounts, LessonFlow lessons) {
        this.mvc = mvc;
        this.accounts = accounts;
        this.lessons = lessons;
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

    public ResultActions answer(String session, String question, Object answer, Cookie user) throws Exception {
        return send(HttpMethod.POST, "/lesson-sessions/" + session + "/attempts",
                Map.of("questionId", question, "clientAttemptId", UUID.randomUUID(), "answer", answer), user);
    }

    public ResultActions complete(String session, Cookie user) throws Exception {
        return send(HttpMethod.POST, "/lesson-sessions/" + session + "/completion", Map.of(), user);
    }

    /** Abre e conclui uma lição sem questões. */
    public ResultActions study(String lesson, Cookie user) throws Exception {
        return complete(openedSession(lesson, user), user).andExpect(status().isOk());
    }
}
