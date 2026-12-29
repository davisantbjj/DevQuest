package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonSessions.StudentQuestion;
import br.com.devquest.assessment.ReviewItems.Due;
import br.com.devquest.assessment.ReviewItems.Item;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.StudyLessons;
import br.com.devquest.content.StudyQuestion;
import br.com.devquest.gamification.Missions.Mission;
import br.com.devquest.gamification.Rewards;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Revisão espaçada: as questões que o aluno errou de primeira voltam em intervalos cada vez maiores. */
@Service
class Reviews {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final StudyLessons lessons;
    private final ReviewItems items;
    private final Rewards rewards;

    Reviews(JdbcClient jdbc, JsonMapper json, StudyLessons lessons, ReviewItems items, Rewards rewards) {
        this.jdbc = jdbc;
        this.json = json;
        this.lessons = lessons;
        this.items = items;
        this.rewards = rewards;
    }

    /** @param dueTotal todas as que estão no dia, mesmo as que não couberam em questions */
    record ReviewQueue(int dueTotal, List<StudentQuestion> questions) {
    }

    record ReviewAttemptRequest(
            @NotNull(message = "Diga qual é a questão.") UUID questionId,
            @NotNull(message = "Falta o código da tentativa.") UUID clientAttemptId,
            @NotNull(message = "Responda antes de enviar.") @Valid Answer answer) {
    }

    record ReviewResult(boolean correct, String feedback, String explanation, Answer solution, LocalDate nextDueOn,
            List<Mission> completedMissions) {
    }

    private record Attempt(UUID questionId, Answer answer, boolean correct, Instant at) {
    }

    @Transactional(readOnly = true)
    public ReviewQueue queue(UUID user, int limit) {
        List<Due> due = items.due(user, items.today(user));
        List<StudentQuestion> questions = IntStream.range(0, Math.min(limit, due.size()))
                .mapToObj(i -> describe(user, due.get(i), i + 1)).toList();
        return new ReviewQueue(due.size(), questions);
    }

    /**
     * Uma resposta por vez que a questão volta, certa ou errada. Vale também a versão que estava no ar quando o aluno
     * abriu a revisão.
     */
    @Transactional
    public ReviewResult answer(UUID user, ReviewAttemptRequest request) {
        StudyQuestion question = lessons.question(request.questionId()).orElseThrow(ApiException::notFound);
        Item item = items.hold(user, question.key()).orElseThrow(ApiException::notFound);
        Optional<Attempt> sent = sent(user, request.clientAttemptId());
        if (sent.isPresent()) {
            return result(user, sent.get());
        }
        LocalDate today = items.today(user);
        if (item.dueOn().isAfter(today)) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_NOT_DUE",
                    "Esta questão ainda não está no dia de revisar.");
        }
        boolean correct = question.accepts(request.answer());
        Instant at = jdbc.sql("""
                        INSERT INTO review_attempts (user_id, question_id, client_attempt_id, answer, is_correct)
                        VALUES (:user, :question, :client, CAST(:answer AS jsonb), :correct) RETURNING attempted_at""")
                .param("user", user)
                .param("question", question.id())
                .param("client", request.clientAttemptId())
                .param("answer", json.writeValueAsString(request.answer()))
                .param("correct", correct)
                .query(OffsetDateTime.class).single().toInstant();
        items.save(user, item.reviewed(correct, today));
        rewards.reviewDone(user, at);
        return result(user, new Attempt(question.id(), request.answer(), correct, at));
    }

    /** Só há uma resposta por vez, então a solução já pode aparecer. Um reenvio recebe o mesmo resultado. */
    private ReviewResult result(UUID user, Attempt attempt) {
        StudyQuestion question = lessons.question(attempt.questionId()).orElseThrow();
        LocalDate next = items.hold(user, question.key()).orElseThrow().dueOn();
        return new ReviewResult(attempt.correct(), question.feedback(attempt.answer()), question.explanation(),
                question.solution(), next, rewards.completedMissions(user, attempt.at()));
    }

    /** A ordem das alternativas muda a cada vez que a questão volta, mas não ao recarregar a página. */
    private StudentQuestion describe(UUID user, Due due, int position) {
        StudyQuestion question = lessons.question(due.question()).orElseThrow();
        UUID seed = UUID.nameUUIDFromBytes((user + ":" + due.key() + ":" + due.dueOn()).getBytes(StandardCharsets.UTF_8));
        return new StudentQuestion(question.id(), position, question.type(), question.prompt(), question.body(seed),
                false, false, 0, null);
    }

    private Optional<Attempt> sent(UUID user, UUID clientAttemptId) {
        return jdbc.sql("SELECT * FROM review_attempts WHERE user_id = :user AND client_attempt_id = :client")
                .param("user", user)
                .param("client", clientAttemptId)
                .query((row, number) -> new Attempt(row.getObject("question_id", UUID.class),
                        json.readValue(row.getString("answer"), Answer.class), row.getBoolean("is_correct"),
                        row.getObject("attempted_at", OffsetDateTime.class).toInstant()))
                .optional();
    }
}
