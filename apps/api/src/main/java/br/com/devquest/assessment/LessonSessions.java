package br.com.devquest.assessment;

import br.com.devquest.content.ContentBlock;
import br.com.devquest.content.Question;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.Reference;
import br.com.devquest.content.StudyLessons;
import br.com.devquest.content.StudyLessons.OnAir;
import br.com.devquest.content.StudyLessons.StudyLesson;
import br.com.devquest.content.StudyQuestion;
import br.com.devquest.progress.LessonAccess;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * A passagem do aluno por uma lição, presa à versão que ele abriu. O gabarito e a explicação de uma questão só saem
 * daqui depois do acerto ou do terceiro erro.
 */
@Service
class LessonSessions {

    /** A partir deste erro, a solução aparece. O aluno ainda precisa responder certo para seguir. */
    private static final int ERRORS_UNTIL_SOLUTION = 3;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final StudyLessons lessons;
    private final LessonAccess access;
    private final ReviewItems reviews;

    LessonSessions(JdbcClient jdbc, JsonMapper json, StudyLessons lessons, LessonAccess access,
            ReviewItems reviews) {
        this.jdbc = jdbc;
        this.json = json;
        this.lessons = lessons;
        this.access = access;
        this.reviews = reviews;
    }

    record LessonSession(UUID id, UUID lessonId, int lessonVersion, String pathSlug, String pathTitle, String title,
            String objective, int estimatedMinutes, int xpReward, List<ContentBlock> content,
            List<Reference> references, List<StudentQuestion> questions, Instant startedAt, Instant completedAt) {
    }

    /** @param lastAttempt a última resposta do aluno e a correção dela, ou null se ainda não respondeu */
    record StudentQuestion(UUID id, int position, Question.Type type, String prompt, Question.Body body,
            boolean hasHint, boolean resolved, int attempts, LastAttempt lastAttempt) {

        /**
         * Para responder uma vez só, sem dica.
         *
         * @param seed a mesma semente dá sempre a mesma ordem de alternativas
         */
        static StudentQuestion unanswered(StudyQuestion question, int position, UUID seed) {
            return new StudentQuestion(question.id(), position, question.type(), question.prompt(),
                    question.body(seed), false, false, 0, null);
        }
    }

    record LastAttempt(Answer answer, AttemptResult result) {
    }

    record AttemptRequest(
            @NotNull(message = "Diga qual é a questão.") UUID questionId,
            @NotNull(message = "Falta o código da tentativa.") UUID clientAttemptId,
            @NotNull(message = "Responda antes de enviar.") @Valid Answer answer) {
    }

    record AttemptResult(boolean correct, int attemptNumber, String feedback, String hint, String explanation,
            Answer solution, int remainingQuestions) {
    }

    /** @param created falso quando a passagem já estava aberta */
    record Opened(LessonSession session, boolean created) {
    }

    /** @param score null enquanto está aberta */
    record Session(UUID id, UUID lessonId, UUID versionId, Instant startedAt, Instant completedAt, Integer score) {
    }

    record Attempt(UUID questionId, UUID clientAttemptId, int number, Answer answer, boolean correct) {
    }

    @Transactional
    public Opened start(UUID user, UUID lessonId) {
        OnAir lesson = lessons.onAir(lessonId).orElseThrow(ApiException::notFound);
        access.open(user, lesson.pathId(), lessonId);
        // O índice one_open_session impede uma segunda aberta. O DO UPDATE não muda nada: serve para esperar um pedido
        // simultâneo, inclusive o que conclui a passagem, e devolver a que ficou aberta. Em linha nova, xmax é 0.
        return jdbc.sql("""
                        INSERT INTO lesson_sessions (user_id, lesson_id, lesson_version_id)
                        VALUES (:user, :lesson, :version)
                        ON CONFLICT (user_id, lesson_id) WHERE completed_at IS NULL
                          DO UPDATE SET user_id = excluded.user_id
                        RETURNING *, xmax = 0 AS created""")
                .param("user", user)
                .param("lesson", lessonId)
                .param("version", lesson.versionId())
                .query((row, number) -> new Opened(describe(session(row, number)), row.getBoolean("created")))
                .single();
    }

    @Transactional(readOnly = true)
    public LessonSession get(UUID user, UUID id) {
        return describe(find(user, id, ""));
    }

    @Transactional
    public AttemptResult answer(UUID user, UUID id, AttemptRequest request) {
        // Segura a passagem: dois envios ao mesmo tempo são corrigidos um depois do outro.
        Session session = find(user, id, " FOR UPDATE");
        List<StudyQuestion> questions = lessons.questions(session.versionId());
        List<Attempt> attempts = attempts(id);
        Optional<Attempt> sent = attempts.stream()
                .filter(attempt -> attempt.clientAttemptId().equals(request.clientAttemptId())).findFirst();
        if (sent.isPresent()) {
            return result(question(questions, sent.get().questionId()), sent.get(), remaining(questions, attempts));
        }
        if (session.completedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_COMPLETED", "Você já concluiu esta lição.");
        }
        StudyQuestion question = question(questions, request.questionId());
        List<Attempt> previous = attempts.stream()
                .filter(attempt -> attempt.questionId().equals(question.id())).toList();
        if (previous.stream().anyMatch(Attempt::correct)) {
            throw new ApiException(HttpStatus.CONFLICT, "QUESTION_ALREADY_RESOLVED", "Você já acertou esta questão.");
        }
        Attempt attempt = new Attempt(question.id(), request.clientAttemptId(), previous.size() + 1,
                request.answer(), question.accepts(request.answer()));
        jdbc.sql("""
                        INSERT INTO question_attempts (session_id, lesson_version_id, question_id, attempt_number,
                          client_attempt_id, answer, is_correct)
                        VALUES (:session, :version, :question, :number, :client, CAST(:answer AS jsonb), :correct)""")
                .param("session", id)
                .param("version", session.versionId())
                .param("question", question.id())
                .param("number", attempt.number())
                .param("client", attempt.clientAttemptId())
                .param("answer", json.writeValueAsString(attempt.answer()))
                .param("correct", attempt.correct())
                .update();
        if (attempt.number() == 1 && !attempt.correct()) {
            reviews.missed(user, session.lessonId(), question.key());
        }
        int remaining = remaining(questions, attempts) - (attempt.correct() ? 1 : 0);
        return result(question, attempt, remaining);
    }

    private LessonSession describe(Session session) {
        StudyLesson lesson = lessons.version(session.versionId());
        List<Attempt> attempts = attempts(session.id());
        int remaining = remaining(lesson.questions(), attempts);
        Map<UUID, Attempt> last = new HashMap<>();
        attempts.forEach(attempt -> last.put(attempt.questionId(), attempt));
        List<StudentQuestion> questions = lesson.questions().stream().map(question -> {
            Attempt attempt = last.get(question.id());
            return new StudentQuestion(question.id(), question.position(), question.type(), question.prompt(),
                    question.body(session.id()), question.hasHint(), attempt != null && attempt.correct(),
                    attempt == null ? 0 : attempt.number(), attempt == null ? null
                            : new LastAttempt(attempt.answer(), result(question, attempt, remaining)));
        }).toList();
        return new LessonSession(session.id(), lesson.lessonId(), lesson.version(), lesson.pathSlug(),
                lesson.pathTitle(), lesson.title(), lesson.objective(), lesson.estimatedMinutes(), lesson.xpReward(),
                lesson.content(), lesson.references(), questions, session.startedAt(), session.completedAt());
    }

    /** O único lugar que decide o que o aluno já pode ver. Um reenvio recebe o mesmo resultado. */
    private static AttemptResult result(StudyQuestion question, Attempt attempt, int remaining) {
        boolean revealed = attempt.correct() || attempt.number() >= ERRORS_UNTIL_SOLUTION;
        return new AttemptResult(attempt.correct(), attempt.number(), question.feedback(attempt.answer()),
                attempt.correct() ? null : question.hint(), revealed ? question.explanation() : null,
                revealed ? question.solution() : null, remaining);
    }

    private static int remaining(List<StudyQuestion> questions, List<Attempt> attempts) {
        return questions.size() - (int) attempts.stream().filter(Attempt::correct).count();
    }

    private static StudyQuestion question(List<StudyQuestion> questions, UUID id) {
        return questions.stream().filter(question -> question.id().equals(id)).findFirst()
                .orElseThrow(ApiException::notFound);
    }

    /** A de outra pessoa responde como se não existisse. */
    Session find(UUID user, UUID id, String lock) {
        return jdbc.sql("SELECT * FROM lesson_sessions WHERE id = :id AND user_id = :user" + lock)
                .param("id", id)
                .param("user", user)
                .query(LessonSessions::session).optional().orElseThrow(ApiException::notFound);
    }

    List<Attempt> attempts(UUID session) {
        return jdbc.sql("SELECT * FROM question_attempts WHERE session_id = :id ORDER BY attempt_number")
                .param("id", session)
                .query((row, number) -> new Attempt(row.getObject("question_id", UUID.class),
                        row.getObject("client_attempt_id", UUID.class), row.getInt("attempt_number"),
                        json.readValue(row.getString("answer"), Answer.class), row.getBoolean("is_correct")))
                .list();
    }

    private static Session session(ResultSet row, int number) throws SQLException {
        OffsetDateTime completed = row.getObject("completed_at", OffsetDateTime.class);
        return new Session(row.getObject("id", UUID.class), row.getObject("lesson_id", UUID.class),
                row.getObject("lesson_version_id", UUID.class),
                row.getObject("started_at", OffsetDateTime.class).toInstant(),
                completed == null ? null : completed.toInstant(), row.getObject("score", Integer.class));
    }
}
