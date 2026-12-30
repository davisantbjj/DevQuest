package br.com.devquest.assessment;

import br.com.devquest.identity.PersonalData;
import br.com.devquest.identity.PersonalRows;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** O que o aluno respondeu nas lições, na revisão, no teste do módulo e no nivelamento. */
@Component
class StudyData implements PersonalData {

    /** A resposta {@code a.answer} com os textos que o aluno viu, no lugar dos códigos das alternativas e dos blocos. */
    private static final String READABLE_ANSWER = """
            CASE
              WHEN a.answer -> 'optionIds' IS NOT NULL THEN (
                SELECT jsonb_agg(o -> 'content' ORDER BY i)
                FROM jsonb_array_elements_text(a.answer -> 'optionIds') WITH ORDINALITY AS chosen(id, i)
                JOIN jsonb_array_elements(q.body -> 'options') AS o ON o ->> 'id' = chosen.id)
              WHEN a.answer -> 'order' IS NOT NULL THEN (
                SELECT jsonb_agg(o -> 'content' ORDER BY i)
                FROM jsonb_array_elements_text(a.answer -> 'order') WITH ORDINALITY AS chosen(id, i)
                JOIN jsonb_array_elements(q.body -> 'blocks') AS o ON o ->> 'id' = chosen.id)
              ELSE a.answer -> 'blanks'
            END""";

    private final JdbcClient jdbc;
    private final PersonalRows rows;

    StudyData(JdbcClient jdbc, PersonalRows rows) {
        this.jdbc = jdbc;
        this.rows = rows;
    }

    @Override
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("passagensPorLicoes", rows.list("""
                SELECT v.title AS "licao", s.started_at AS "comecadaEm", s.completed_at AS "concluidaEm",
                  s.score AS "nota",
                  (SELECT coalesce(json_agg(json_build_object('pergunta', q.prompt, 'tentativa', a.attempt_number,
                      'resposta', %s, 'certa', a.is_correct, 'respondidaEm', a.attempted_at)
                      ORDER BY a.attempted_at), '[]')
                   FROM question_attempts a JOIN questions q ON q.id = a.question_id
                   WHERE a.session_id = s.id) AS "respostas"
                FROM lesson_sessions s JOIN lesson_versions v ON v.id = s.lesson_version_id
                WHERE s.user_id = :user ORDER BY s.started_at""".formatted(READABLE_ANSWER), user));
        data.put("respostasNaRevisao", rows.list("""
                SELECT q.prompt AS "pergunta", %s AS "resposta", a.is_correct AS "certa", a.attempted_at AS "respondidaEm"
                FROM review_attempts a JOIN questions q ON q.id = a.question_id
                WHERE a.user_id = :user ORDER BY a.attempted_at""".formatted(READABLE_ANSWER), user));
        data.put("revisoesMarcadas", rows.list("""
                SELECT q.prompt AS "pergunta", r.due_on AS "para", r.interval_days AS "intervaloEmDias"
                FROM review_items r JOIN LATERAL (
                  SELECT q.prompt FROM questions q JOIN lesson_versions v ON v.id = q.lesson_version_id
                  WHERE q.question_key = r.question_key AND v.published_at IS NOT NULL
                  ORDER BY v.version DESC LIMIT 1) q ON true
                WHERE r.user_id = :user ORDER BY r.due_on""", user));
        // Em um teste aberto, a correção ainda não foi mostrada ao aluno.
        data.put("testesDeModulo", rows.list("""
                SELECT m.title AS "modulo", t.started_at AS "comecadoEm", t.finished_at AS "terminadoEm",
                  t.score AS "nota", t.passed AS "passou",
                  (SELECT coalesce(json_agg(json_build_object('pergunta', q.prompt, 'resposta', %s,
                      'certa', CASE WHEN t.finished_at IS NOT NULL THEN a.is_correct END) ORDER BY a.position), '[]')
                   FROM placement_test_questions a JOIN questions q ON q.id = a.question_id
                   WHERE a.test_id = t.id) AS "respostas"
                FROM placement_tests t JOIN modules m ON m.id = t.module_id
                WHERE t.user_id = :user ORDER BY t.started_at""".formatted(READABLE_ANSWER), user));
        data.put("nivelamentos", rows.list("""
                SELECT n.started_at AS "comecadoEm", n.finished_at AS "terminadoEm", n.overall_level AS "nivel",
                  n.accepted_at AS "aceitoEm",
                  (SELECT coalesce(json_agg(json_build_object('trilha', p.title, 'jaEstudou', t.has_experience,
                      'nivel', t.level) ORDER BY t.position), '[]')
                   FROM level_assessment_paths t JOIN learning_paths p ON p.id = t.path_id
                   WHERE t.assessment_id = n.id) AS "trilhas",
                  (SELECT coalesce(json_agg(json_build_object('pergunta', q.prompt, 'resposta', %s,
                      'certa', CASE WHEN n.finished_at IS NOT NULL THEN a.is_correct END,
                      'respondidaEm', a.answered_at) ORDER BY a.position), '[]')
                   FROM level_assessment_answers a JOIN questions q ON q.id = a.question_id
                   WHERE a.assessment_id = n.id) AS "respostas"
                FROM level_assessments n WHERE n.user_id = :user ORDER BY n.started_at"""
                .formatted(READABLE_ANSWER), user));
        return data;
    }

    /** Ficam o acerto e a nota, que medem as questões. O texto digitado sai, porque pode ter dados da pessoa. */
    @Override
    public void erase(UUID user) {
        for (String sql : List.of(
                "DELETE FROM review_items WHERE user_id = :user",
                "UPDATE review_attempts SET answer = '{}' WHERE user_id = :user",
                """
                UPDATE question_attempts a SET answer = '{}' FROM lesson_sessions s
                WHERE s.id = a.session_id AND s.user_id = :user""",
                """
                UPDATE placement_test_questions a SET answer = NULL FROM placement_tests t
                WHERE t.id = a.test_id AND t.user_id = :user""",
                """
                UPDATE level_assessment_answers a SET answer = NULL FROM level_assessments n
                WHERE n.id = a.assessment_id AND n.user_id = :user""")) {
            jdbc.sql(sql).param("user", user).update();
        }
    }
}
