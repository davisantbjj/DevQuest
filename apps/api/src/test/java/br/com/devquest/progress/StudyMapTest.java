package br.com.devquest.progress;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.StudyFlow;
import br.com.devquest.StudyFlow.Path;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class})
class StudyMapTest {

    private static final String STATES = "$.modules[*].units[*].lessons[*].state";

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

    private Cookie admin;
    private Cookie student;

    @BeforeEach
    void entra() throws Exception {
        admin = accounts.staffSession("ADMIN");
        student = study.student();
    }

    @Test
    void oMapaMostraOEstadoDeCadaLicao() throws Exception {
        Path path = study.path(admin, List.of(), "A", "B", "C");
        String url = "/learning-paths/" + path.slug();

        study.read(url).andExpect(jsonPath(STATES, contains("AVAILABLE", "LOCKED", "LOCKED")))
                .andExpect(jsonPath("$.path.enrollment").isEmpty());
        study.read(url, student).andExpect(jsonPath("$.path.enrollment").isEmpty());

        for (int i = 0; i < 2; i++) {
            study.enroll(path.id(), student).andExpect(status().isOk())
                    .andExpect(jsonPath("$.path.enrollment.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.completedAt").isEmpty())
                    .andExpect(jsonPath("$.nextLesson.title").value("A"));
        }
        study.study(path.lessons().get(0), student);
        study.openedSession(path.lessons().get(1), student);

        study.read(url, student).andExpect(jsonPath(STATES, contains("COMPLETED", "IN_PROGRESS", "LOCKED")))
                .andExpect(jsonPath("$.modules[0].units[0].lessons[0].bestScore").value(100))
                .andExpect(jsonPath("$.path.enrollment.completedLessons").value(1))
                .andExpect(jsonPath("$.path.enrollment.progressPercent").value(33));
        study.read("/me/enrollments", student)
                .andExpect(jsonPath("$[*].path.id", contains(path.id())))
                .andExpect(jsonPath("$[0].nextLesson.state").value("IN_PROGRESS"));
        study.read(url, study.student()).andExpect(jsonPath(STATES, contains("AVAILABLE", "LOCKED", "LOCKED")));

        // Refazer não tira a conclusão.
        study.openedSession(path.lessons().get(0), student);
        study.read(url, student).andExpect(jsonPath(STATES, contains("COMPLETED", "IN_PROGRESS", "LOCKED")));
    }

    @Test
    void licaoArquivadaSaiDoCaminhoEDosPreRequisitos() throws Exception {
        Path path = study.path(admin, List.of(), "A", "B", "C");
        Path other = study.path(admin, List.of(), "De outra trilha");
        lessons.send(HttpMethod.PUT, "/lessons/" + path.lessons().get(1) + "/prerequisites",
                Map.of("prerequisiteLessonIds", other.lessons()), admin).andExpect(status().is2xxSuccessful());
        study.enroll(path.id(), student);
        study.study(path.lessons().get(0), student);
        String url = "/learning-paths/" + path.slug();

        study.read(url, student).andExpect(jsonPath(STATES, contains("COMPLETED", "LOCKED", "LOCKED")))
                .andExpect(jsonPath("$.modules[0].units[0].lessons[1].missingPrerequisites[*].title",
                        contains("De outra trilha")));
        study.read("/me/enrollments", student).andExpect(jsonPath("$[0].nextLesson.state").value("LOCKED"));

        archive(other.lessons().get(0));
        study.read(url, student).andExpect(jsonPath(STATES, contains("COMPLETED", "AVAILABLE", "LOCKED")));
        archive(path.lessons().get(1));
        study.read(url, student).andExpect(jsonPath(STATES, contains("COMPLETED", "AVAILABLE")));
    }

    @Test
    void preRequisitoDeTrilhaAvisaMasNaoImpede() throws Exception {
        Path first = study.path(admin, List.of(), "A");
        Path second = study.path(admin, List.of(), "B");
        Map<String, Object> current = JsonPath.read(LessonFlow.body(
                study.read("/admin/learning-paths/" + second.id(), admin)), "$");
        lessons.send(HttpMethod.PUT, "/learning-paths/" + second.id(), Map.of("areaId", current.get("areaId"),
                "slug", second.slug(), "title", "Segunda", "difficulty", "BEGINNER",
                "prerequisitePathIds", List.of(first.id())), admin).andExpect(status().isOk());

        study.enroll(second.id(), student).andExpect(status().isOk());
        study.open(second.lessons().get(0), student).andExpect(status().isCreated());
        study.read("/learning-paths/" + second.slug(), student)
                .andExpect(jsonPath("$.prerequisites[0].met").value(false));
        study.enroll(first.id(), student);
        study.study(first.lessons().get(0), student);
        study.read("/learning-paths/" + second.slug(), student)
                .andExpect(jsonPath("$.prerequisites[0].met").value(true));
    }

    @Test
    void aJornadaLevaDeUmaTrilhaAOutra() throws Exception {
        Path first = study.path(admin, List.of(), "A");
        Path second = study.path(admin, List.of(), "B");
        String slug = LessonFlow.newSlug();
        String journey = JsonPath.read(LessonFlow.body(lessons.post("/journeys", Map.of("slug", slug,
                "title", "Do zero", "description", "", "status", "PUBLISHED",
                "pathIds", List.of(first.id(), second.id())), admin).andExpect(status().isCreated())), "$.id");

        study.read("/me/journey", student).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_ACTIVE_JOURNEY"));
        choose(journey).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentPath.id").value(first.id()))
                .andExpect(jsonPath("$.currentPath.enrollment.status").value("ACTIVE"))
                .andExpect(jsonPath("$.nextLesson.title").value("A"));

        study.study(first.lessons().get(0), student);
        study.read("/me/journey", student)
                .andExpect(jsonPath("$.completedPaths").value(1))
                .andExpect(jsonPath("$.progressPercent").value(50))
                .andExpect(jsonPath("$.currentPath.id").value(second.id()))
                .andExpect(jsonPath("$.nextLesson.title").value("B"));
        // A trilha seguinte começa sozinha, sem pedir matrícula.
        study.study(second.lessons().get(0), student);
        study.read("/me/journey", student)
                .andExpect(jsonPath("$.progressPercent").value(100))
                .andExpect(jsonPath("$.currentPath").isEmpty())
                .andExpect(jsonPath("$.nextLesson").isEmpty());
        study.read("/journeys/" + slug, student)
                .andExpect(jsonPath("$.paths[*].enrollment.status", contains("COMPLETED", "COMPLETED")));

        study.send(HttpMethod.DELETE, "/me/journey", Map.of(), student).andExpect(status().isNoContent());
        study.read("/me/journey", student).andExpect(status().isNotFound());
        study.read("/me/enrollments", student).andExpect(jsonPath("$.length()").value(2));
        choose(UUID.randomUUID().toString()).andExpect(status().isNotFound());
    }

    @Test
    void soComecaTrilhaPublicadaEComConta() throws Exception {
        study.enroll(lessons.path(admin), student).andExpect(status().isNotFound());
        study.read("/me/enrollments").andExpect(status().isUnauthorized());
        study.read("/me/journey").andExpect(status().isUnauthorized());
    }

    private ResultActions choose(String journey) throws Exception {
        return study.send(HttpMethod.PUT, "/me/journey", Map.of("journeyId", journey), student);
    }

    private void archive(String lesson) throws Exception {
        lessons.post("/lessons/" + lesson + "/archive", Map.of(), admin).andExpect(status().is2xxSuccessful());
    }
}
