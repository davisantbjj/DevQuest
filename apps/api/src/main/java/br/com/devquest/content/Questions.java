package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import br.com.devquest.shared.error.FieldProblem;
import java.sql.Array;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** As questões de uma versão. Quem chama abre a transação e segura a linha da versão. */
@Repository
class Questions {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    Questions(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    List<Question> of(UUID versionId) {
        return stored(versionId).stream().map(StudyQuestion::question).toList();
    }

    /** As mesmas questões, com o código que as respostas do aluno guardam. */
    List<StudyQuestion> stored(UUID versionId) {
        return read("q.lesson_version_id = :id ORDER BY q.position", versionId);
    }

    /** Vazio se a versão da questão nunca foi ao ar. */
    Optional<StudyQuestion> published(UUID id) {
        return read("""
                q.id = :id AND EXISTS (SELECT 1 FROM lesson_versions v
                  WHERE v.id = q.lesson_version_id AND v.published_at IS NOT NULL)""", id).stream().findFirst();
    }

    private List<StudyQuestion> read(String filter, UUID id) {
        return jdbc.sql("""
                        SELECT q.*, ARRAY(SELECT s.id FROM question_skills qs JOIN skills s ON s.id = qs.skill_id
                          WHERE qs.question_id = q.id ORDER BY s.name, s.id) AS skill_ids
                        FROM questions q WHERE\s""" + filter)
                .param("id", id)
                .query((row, number) -> {
                    Array skills = row.getArray("skill_ids");
                    Question question = new Question(row.getObject("question_key", UUID.class),
                            Question.Type.valueOf(row.getString("type")), row.getString("prompt"),
                            json.readValue(row.getString("body"), Question.Body.class),
                            json.readValue(row.getString("answer_key"), Question.Key.class), row.getString("hint"),
                            row.getString("explanation"), List.of((UUID[]) skills.getArray()));
                    return new StudyQuestion(row.getObject("id", UUID.class), row.getInt("position"), question);
                })
                .list();
    }

    /** Troca todas pelas recebidas. O id muda a cada vez, mas nada aponta para uma questão de rascunho. */
    void replace(UUID versionId, UUID lessonId, List<Question> questions) {
        List<FieldProblem> mismatches = QuestionRules.mismatches(questions);
        if (!mismatches.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ANSWER_KEY_INVALID",
                    "Nada foi salvo. Há um gabarito que não combina com a questão.", mismatches);
        }
        requireOwnKeys(lessonId, questions);
        requireSkills(questions);
        jdbc.sql("DELETE FROM questions WHERE lesson_version_id = :version").param("version", versionId).update();
        for (int i = 0; i < questions.size(); i++) {
            Question question = questions.get(i);
            UUID id = jdbc.sql("""
                            INSERT INTO questions (lesson_version_id, question_key, position, type, prompt, body,
                              answer_key, hint, explanation)
                            VALUES (:version, :key, :position, :type, :prompt, CAST(:body AS jsonb),
                              CAST(:answer AS jsonb), :hint, :explanation) RETURNING id""")
                    .param("version", versionId)
                    .param("key", question.questionKey() == null ? UUID.randomUUID() : question.questionKey())
                    .param("position", i + 1)
                    .param("type", question.type().name())
                    .param("prompt", question.prompt())
                    .param("body", json.writeValueAsString(question.body()))
                    .param("answer", json.writeValueAsString(question.answerKey()))
                    .param("hint", question.hint())
                    .param("explanation", question.explanation())
                    .query(UUID.class).single();
            for (UUID skill : new HashSet<>(question.skillIds())) {
                jdbc.sql("INSERT INTO question_skills (question_id, skill_id) VALUES (:question, :skill)")
                        .param("question", id)
                        .param("skill", skill)
                        .update();
            }
        }
    }

    /** As cópias guardam o question_key: para o aluno, continuam sendo as mesmas questões. */
    void copy(UUID fromVersion, UUID toVersion) {
        jdbc.sql("""
                        INSERT INTO questions (lesson_version_id, question_key, position, type, prompt, body,
                          answer_key, hint, explanation)
                        SELECT :to, question_key, position, type, prompt, body, answer_key, hint, explanation
                        FROM questions WHERE lesson_version_id = :from""")
                .param("from", fromVersion)
                .param("to", toVersion)
                .update();
        jdbc.sql("""
                        INSERT INTO question_skills (question_id, skill_id)
                        SELECT copy.id, qs.skill_id
                        FROM question_skills qs JOIN questions original ON original.id = qs.question_id
                          JOIN questions copy ON copy.question_key = original.question_key
                        WHERE original.lesson_version_id = :from AND copy.lesson_version_id = :to""")
                .param("from", fromVersion)
                .param("to", toVersion)
                .update();
    }

    /** O histórico e a revisão do aluno seguem o question_key, por isso duas questões nunca o dividem. */
    private void requireOwnKeys(UUID lessonId, List<Question> questions) {
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < questions.size(); i++) {
            UUID key = questions.get(i).questionKey();
            if (key == null) {
                continue;
            }
            boolean taken = !seen.add(key) || jdbc.sql("""
                            SELECT EXISTS (SELECT FROM questions q JOIN lesson_versions v ON v.id = q.lesson_version_id
                              WHERE q.question_key = :key AND v.lesson_id <> :lesson)""")
                    .param("key", key)
                    .param("lesson", lessonId)
                    .query(Boolean.class).single();
            if (taken) {
                throw ApiException.invalidField("questions[" + i + "].questionKey",
                        "Esta questão já existe em outro lugar. Crie uma nova.");
            }
        }
    }

    private void requireSkills(List<Question> questions) {
        Set<UUID> known = new HashSet<>(jdbc.sql("SELECT id FROM skills").query(UUID.class).list());
        for (int i = 0; i < questions.size(); i++) {
            if (!known.containsAll(questions.get(i).skillIds())) {
                throw ApiException.invalidField("questions[" + i + "].skillIds",
                        "Uma das habilidades escolhidas não existe.");
            }
        }
    }
}
