package br.com.devquest.assessment;

import static br.com.devquest.PlacementFlow.RIGHT;
import static br.com.devquest.PlacementFlow.WRONG;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.PlacementFlow;
import br.com.devquest.StudyFlow;
import br.com.devquest.StudyFlow.Path;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class})
class SkillProgressTest {

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

    @Test
    void soAPrimeiraTentativaContaERefazerRecupera() throws Exception {
        Cookie admin = accounts.staffSession("ADMIN");
        Cookie student = study.student();
        String area = JsonPath.read(LessonFlow.body(lessons.post("/areas",
                Map.of("slug", LessonFlow.newSlug(), "title", "Área", "status", "PUBLISHED"), admin)), "$.id");
        String skill = JsonPath.read(LessonFlow.body(lessons.post("/skills",
                Map.of("code", LessonFlow.newSlug(), "name", "Laços", "areaId", area), admin)
                .andExpect(status().isCreated())), "$.id");
        Path path = study.path(admin, Collections.nCopies(10, PlacementFlow.choice(List.of(skill))), "A");
        study.enroll(path.id(), student);
        study.read("/me/skills", student).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));

        solve(path.lessons().getFirst(), 3, student);
        study.read("/me/skills", student).andExpect(jsonPath("$[0].name").value("Laços"))
                .andExpect(jsonPath("$[0].questionsAnswered").value(10))
                .andExpect(jsonPath("$[0].firstTryPercent").value(70))
                .andExpect(jsonPath("$[0].mastered").value(false));
        solve(path.lessons().getFirst(), 2, student);
        study.read("/me/skills", student).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].questionsAnswered").value(10))
                .andExpect(jsonPath("$[0].firstTryPercent").value(80))
                .andExpect(jsonPath("$[0].mastered").value(true));
        study.read("/me/skills").andExpect(status().isUnauthorized());
    }

    private void solve(String lesson, int misses, Cookie student) throws Exception {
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
}
