package br.com.devquest.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.StudyFlow;
import br.com.devquest.StudyFlow.Path;
import br.com.devquest.assessment.LessonSessions.Attempt;
import br.com.devquest.content.LessonFlow;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class})
class LessonCompletionTest {

    private static final Map<String, Object> RIGHT = Map.of("optionIds", List.of("a"));
    private static final Map<String, Object> WRONG = Map.of("optionIds", List.of("b"));

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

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
    void concluirPagaXpELiberaASeguinte() throws Exception {
        Path path = enrolled(List.of(choice(), choice(), choice()), "A", "B");
        String opened = LessonFlow.body(study.open(path.lessons().get(0), student));
        String session = JsonPath.read(opened, "$.id");
        List<String> questions = JsonPath.read(opened, "$.questions[*].id");
        study.answer(session, questions.get(0), WRONG, student);
        for (String question : questions.subList(0, 2)) {
            study.answer(session, question, RIGHT, student);
        }
        study.complete(session, student).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("QUESTIONS_PENDING"));
        study.answer(session, questions.get(2), RIGHT, student);

        String first = LessonFlow.body(study.complete(session, student).andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(66))
                .andExpect(jsonPath("$.firstCompletion").value(true))
                .andExpect(jsonPath("$.xpEarned").value(20))
                .andExpect(jsonPath("$.xpBreakdown[*].source", contains("LESSON")))
                .andExpect(jsonPath("$.stats.totalXp").value(25))
                .andExpect(jsonPath("$.completedMissions[*].title", contains("Conclua 1 lição hoje")))
                .andExpect(jsonPath("$.completedMissions[0].xpReward").value(5))
                .andExpect(jsonPath("$.pathCompleted").value(false))
                .andExpect(jsonPath("$.nextLesson.title").value("B"))
                .andExpect(jsonPath("$.nextLesson.state").value("AVAILABLE")));
        assertThat(LessonFlow.body(study.complete(session, student).andExpect(status().isOk()))).isEqualTo(first);
        study.open(path.lessons().get(1), student).andExpect(status().isCreated());
    }

    @Test
    void refazerNaoPagaDeNovoNemOBonusMasMelhoraANota() throws Exception {
        Path path = enrolled(List.of(choice()), "A");
        String lesson = path.lessons().get(0);
        solve(lesson, true);
        String again = solve(lesson, false);
        study.complete(again, student)
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.firstCompletion").value(false))
                .andExpect(jsonPath("$.xpEarned").value(0))
                .andExpect(jsonPath("$.xpBreakdown").isEmpty())
                .andExpect(jsonPath("$.pathCompleted").value(false))
                .andExpect(jsonPath("$.completedMissions").isEmpty())
                .andExpect(jsonPath("$.stats.totalXp").value(25));
        solve(lesson, true);
        study.read("/learning-paths/" + path.slug(), student)
                .andExpect(jsonPath("$.modules[0].units[0].lessons[0].bestScore").value(100));
        study.read("/me/history", student).andExpect(jsonPath("$.items[*].xpEarned", contains(0, 0, 20)))
                .andExpect(jsonPath("$.items[*].score", contains(0, 100, 0)));
    }

    @Test
    void bonusSoComTudoCertoDePrimeira() throws Exception {
        Path path = enrolled(List.of(choice()), "A");
        String session = solve(path.lessons().get(0), false);
        study.complete(session, student)
                .andExpect(jsonPath("$.xpEarned").value(30))
                .andExpect(jsonPath("$.xpBreakdown[*].source", contains("LESSON", "LESSON_BONUS")))
                .andExpect(jsonPath("$.pathCompleted").value(true))
                .andExpect(jsonPath("$.nextLesson").isEmpty());
        // Uma lição só de leitura não leva o bônus.
        study.study(enrolled(List.of(), "Leitura").lessons().get(0), student)
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.xpEarned").value(20))
                .andExpect(jsonPath("$.stats.totalXp").value(55));
    }

    @Test
    void licaoQueValeZeroConcluiSemPagar() throws Exception {
        String path = lessons.path(admin);
        LessonFlow.Lesson lesson = lessons.lesson(lessons.unitIn(path, admin), "A", admin);
        Map<String, Object> input = LessonFlow.input(0, "A");
        input.put("xpReward", 0);
        lessons.save(lesson.version(), input, admin).andExpect(status().isOk());
        lessons.publish(lesson.version(), admin);
        lessons.publishPath(path, admin);
        study.enroll(path, student);
        study.study(lesson.id(), student).andExpect(jsonPath("$.firstCompletion").value(true))
                .andExpect(jsonPath("$.xpEarned").value(0));
    }

    @Test
    void dezConclusoesAoMesmoTempoPagamUmaVez() throws Exception {
        String session = study.openedSession(enrolled(List.of(), "A").lessons().get(0), student);
        List<String> bodies = together(IntStream.range(0, 10)
                .<Callable<String>>mapToObj(i -> () -> LessonFlow.body(
                        study.complete(session, student).andExpect(status().isOk()))).toList());
        assertThat(bodies).hasSize(10).containsOnly(bodies.getFirst());
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(25));
        assertThat(ledger(session)).containsExactly(20);
    }

    @Test
    void asDuasUltimasLicoesJuntasConcluemATrilhaUmaVezESomamOTotal() throws Exception {
        // Só acontece se uma lição mudar de lugar depois de aberta; por isso a segunda passagem entra pelo banco.
        Path other = enrolled(List.of(), "C", "D");
        String c = study.openedSession(other.lessons().get(0), student);
        jdbc.sql("""
                        INSERT INTO lesson_sessions (user_id, lesson_id, lesson_version_id)
                        SELECT s.user_id, v.lesson_id, v.id FROM lesson_sessions s, lesson_versions v
                        WHERE s.id = ? AND v.lesson_id = ?""")
                .param(UUID.fromString(c)).param(UUID.fromString(other.lessons().get(1))).update();
        String d = jdbc.sql("SELECT id FROM lesson_sessions WHERE lesson_id = ?")
                .param(UUID.fromString(other.lessons().get(1))).query(String.class).single();
        List<Boolean> finished = together(List.of(
                () -> JsonPath.read(LessonFlow.body(study.complete(c, student)), "$.pathCompleted"),
                () -> JsonPath.read(LessonFlow.body(study.complete(d, student)), "$.pathCompleted")));
        assertThat(finished).containsExactlyInAnyOrder(true, false);
        study.read("/me/gamification", student).andExpect(jsonPath("$.totalXp").value(45));
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM student_stats s WHERE total_xp <>
                          (SELECT sum(amount) FROM xp_transactions x WHERE x.user_id = s.user_id)""")
                .query(Integer.class).single()).isZero();
    }

    @Test
    void subirDeNivelEConquistasAparecemUmaVezEIguaisAoRepetir() throws Exception {
        Path path = enrolled(List.of(), "A", "B", "C");
        study.study(path.lessons().get(0), student).andExpect(jsonPath("$.leveledUp").value(false))
                .andExpect(jsonPath("$.unlockedAchievements[*].code", contains("FIRST_LESSON")))
                .andExpect(jsonPath("$.stats.xpForNextLevel").value(50))
                .andExpect(jsonPath("$.stats.currentStreak").value(1))
                .andExpect(jsonPath("$.stats.studiedToday").value(true));
        study.study(path.lessons().get(1), student).andExpect(jsonPath("$.leveledUp").value(false))
                .andExpect(jsonPath("$.unlockedAchievements").isEmpty());
        String last = study.openedSession(path.lessons().get(2), student);
        String first = LessonFlow.body(study.complete(last, student).andExpect(jsonPath("$.leveledUp").value(true))
                .andExpect(jsonPath("$.stats.level").value(2))
                .andExpect(jsonPath("$.stats.xpForCurrentLevel").value(50))
                .andExpect(jsonPath("$.stats.xpForNextLevel").value(120))
                .andExpect(jsonPath("$.unlockedAchievements[*].code", contains("FIRST_PATH"))));
        assertThat(LessonFlow.body(study.complete(last, student))).isEqualTo(first);

        study.read("/me/achievements", student).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].code").value("FIRST_PATH"))
                .andExpect(jsonPath("$[0].unlockedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].code").value("FIRST_LESSON"))
                .andExpect(jsonPath("$[2].code").value("TEN_LESSONS"))
                .andExpect(jsonPath("$[2].unlockedAt").isEmpty())
                .andExpect(jsonPath("$[2].progress").value(3))
                .andExpect(jsonPath("$[2].threshold").value(10))
                .andExpect(jsonPath("$[?(@.code == 'PERFECT_FIVE')].progress", contains(0)));
        study.read("/me/achievements").andExpect(status().isUnauthorized());
    }

    @Test
    void soAPrimeiraPassagemContaComoLicaoPerfeita() throws Exception {
        Path path = enrolled(List.of(choice()), "A", "B");
        solve(path.lessons().get(0), true);
        solve(path.lessons().get(0), false);
        solve(path.lessons().get(1), false);
        solve(path.lessons().get(1), true);
        study.read("/me/achievements", student)
                .andExpect(jsonPath("$[?(@.code == 'PERFECT_FIVE')].progress", contains(1)))
                .andExpect(jsonPath("$[?(@.code == 'TEN_LESSONS')].progress", contains(2)));
    }

    @Test
    void habilidadeDominadaComOitentaPorCentoEmDezQuestoes() throws Exception {
        String area = JsonPath.read(LessonFlow.body(lessons.send(HttpMethod.POST, "/areas",
                Map.of("slug", "area-" + UUID.randomUUID(), "title", "Área", "status", "PUBLISHED"), admin)), "$.id");
        String skill = JsonPath.read(LessonFlow.body(lessons.send(HttpMethod.POST, "/skills",
                Map.of("code", "s-" + UUID.randomUUID(), "name", "Variáveis", "areaId", area), admin)), "$.id");
        Map<String, Object> question = new HashMap<>(choice());
        question.put("skillIds", List.of(skill));
        Path path = enrolled(Collections.nCopies(10, question), "A");
        solveAll(path.lessons().get(0), 3).andExpect(jsonPath("$.unlockedAchievements[*].code",
                containsInAnyOrder("FIRST_LESSON", "FIRST_PATH")));
        // Ao refazer, vale o acerto mais recente de cada questão.
        solveAll(path.lessons().get(0), 2)
                .andExpect(jsonPath("$.unlockedAchievements[*].code", contains("SKILL_MASTERED")));
    }

    @Test
    void trilhaConcluidaContinuaConcluidaQuandoGanhaLicaoNova() throws Exception {
        Path path = enrolled(List.of(), "A");
        study.study(path.lessons().get(0), student).andExpect(jsonPath("$.pathCompleted").value(true));
        lessons.publishedLesson(path.unit(), "B", 5, admin);
        study.read("/me/enrollments", student)
                .andExpect(jsonPath("$[0].path.enrollment.status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].completedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].nextLesson.title").value("B"));
    }

    @Test
    void trilhaForaDoArNoMeioAindaDeixaConcluir() throws Exception {
        Path path = enrolled(List.of(), "A", "B");
        String session = study.openedSession(path.lessons().get(0), student);
        lessons.send(HttpMethod.PUT, "/learning-paths/" + path.id() + "/status",
                Map.of("status", "ARCHIVED"), admin).andExpect(status().isOk());
        study.complete(session, student).andExpect(status().isOk())
                .andExpect(jsonPath("$.xpEarned").value(20))
                .andExpect(jsonPath("$.nextLesson").isEmpty());
        study.read("/me/history", student).andExpect(jsonPath("$.items[*].title", contains("A")));
    }

    @Test
    void historicoEmPaginasEDeCadaUm() throws Exception {
        Path path = enrolled(List.of(), "A", "B", "C");
        for (String lesson : path.lessons()) {
            study.study(lesson, student);
        }
        study.read("/me/history?size=2", student).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].title", contains("C", "B")))
                .andExpect(jsonPath("$.items[0].pathTitle").value("Trilha"))
                .andExpect(jsonPath("$.items[0].score").value(100))
                .andExpect(jsonPath("$.items[0].completedAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].xpEarned").value(20))
                .andExpect(jsonPath("$.page.totalItems").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));
        study.read("/me/history?size=2&page=1", student).andExpect(jsonPath("$.items[*].title", contains("A")));
        study.read("/me/history?size=101", student).andExpect(status().isBadRequest());
        study.read("/me/history").andExpect(status().isUnauthorized());
        study.read("/me/gamification").andExpect(status().isUnauthorized());

        Cookie other = study.student();
        study.read("/me/history", other).andExpect(jsonPath("$.items").isEmpty());
        study.read("/me/gamification", other).andExpect(jsonPath("$.totalXp").value(0));
        study.complete(study.openedSession(path.lessons().get(0), student), other).andExpect(status().isNotFound());
    }

    @Test
    void aNotaSoChegaACemComTudoCertoDePrimeira() {
        List<Attempt> attempts = new ArrayList<>(IntStream.range(0, 199)
                .mapToObj(i -> attempt(1, true)).toList());
        attempts.add(attempt(1, false));
        attempts.add(attempt(2, true));
        assertThat(LessonCompletions.score(attempts, 200)).isEqualTo(99);
        assertThat(LessonCompletions.score(attempts.subList(0, 1), 1)).isEqualTo(100);
        assertThat(LessonCompletions.score(List.of(), 0)).isEqualTo(100);
    }

    /** Responde a única questão, errando antes ou não, e conclui. */
    private String solve(String lesson, boolean missFirst) throws Exception {
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");
        String question = JsonPath.read(opened, "$.questions[0].id");
        if (missFirst) {
            study.answer(session, question, WRONG, student);
        }
        study.answer(session, question, RIGHT, student);
        study.complete(session, student).andExpect(status().isOk());
        return session;
    }

    /** Erra as primeiras questões antes de acertar todas, e conclui. */
    private ResultActions solveAll(String lesson, int misses) throws Exception {
        String opened = LessonFlow.body(study.open(lesson, student));
        String session = JsonPath.read(opened, "$.id");
        List<String> questions = JsonPath.read(opened, "$.questions[*].id");
        for (String question : questions.subList(0, misses)) {
            study.answer(session, question, WRONG, student);
        }
        for (String question : questions) {
            study.answer(session, question, RIGHT, student);
        }
        return study.complete(session, student).andExpect(status().isOk());
    }

    private Path enrolled(List<Object> questions, String... titles) throws Exception {
        Path path = study.path(admin, questions, titles);
        study.enroll(path.id(), student).andExpect(status().isOk());
        return path;
    }

    private List<Integer> ledger(String session) {
        return jdbc.sql("SELECT amount FROM xp_transactions WHERE source_id = ?").param(UUID.fromString(session))
                .query(Integer.class).list();
    }

    private static <T> List<T> together(List<Callable<T>> tasks) throws Exception {
        List<T> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
            for (Future<T> done : pool.invokeAll(tasks)) {
                results.add(done.get());
            }
        }
        return results;
    }

    private static Attempt attempt(int number, boolean correct) {
        return new Attempt(UUID.randomUUID(), UUID.randomUUID(), number, null, correct);
    }

    private static Map<String, Object> choice() {
        return Map.of("type", "SINGLE_CHOICE", "prompt", "Qual?",
                "body", Map.of("options", List.of(Map.of("id", "a", "content", "Um"),
                        Map.of("id", "b", "content", "Dois"))),
                "answerKey", Map.of("correctOptionIds", List.of("a")),
                "explanation", "Porque sim.", "skillIds", List.of());
    }
}
