package br.com.devquest;

import br.com.devquest.content.LessonFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Trilhas com vários módulos, para o nivelamento e o teste do módulo. */
@Component
public class PlacementFlow {

    /** Toda questão daqui tem esta resposta certa. */
    public static final Map<String, Object> RIGHT = Map.of("optionIds", List.of("a"));
    public static final Map<String, Object> WRONG = Map.of("optionIds", List.of("b"));

    private final LessonFlow lessons;
    private final StudyFlow study;

    PlacementFlow(LessonFlow lessons, StudyFlow study) {
        this.lessons = lessons;
        this.study = study;
    }

    /** @param lessons uma por módulo, na mesma ordem */
    public record Path(String id, String slug, List<String> modules, List<String> lessons) {
    }

    public Path path(Cookie admin, int modules, int questions) throws Exception {
        String path = lessons.path(admin);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < modules; i++) {
            ids.add(lessons.publishedLesson(lessons.unitIn(path, admin), "Lição " + (i + 1),
                    Collections.nCopies(questions, choice(List.of())), admin).id());
        }
        String slug = lessons.publishPath(path, admin);
        return new Path(path, slug, JsonPath.read(LessonFlow.body(study.read("/learning-paths/" + slug)),
                "$.modules[*].id"), ids);
    }

    public static Map<String, Object> choice(List<String> skills) {
        return Map.of("type", "SINGLE_CHOICE", "prompt", "Qual?",
                "body", Map.of("options", List.of(Map.of("id", "a", "content", "Um"),
                        Map.of("id", "b", "content", "Dois"))),
                "answerKey", Map.of("correctOptionIds", List.of("a")),
                "hint", "Pense.", "explanation", "Porque sim.", "skillIds", skills);
    }
}
