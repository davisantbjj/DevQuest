package br.com.devquest.progress;

import br.com.devquest.identity.PersonalData;
import br.com.devquest.identity.PersonalRows;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Trilhas, jornada e o resumo de cada lição. */
@Component
class ProgressData implements PersonalData {

    private final JdbcClient jdbc;
    private final PersonalRows rows;

    ProgressData(JdbcClient jdbc, PersonalRows rows) {
        this.jdbc = jdbc;
        this.rows = rows;
    }

    @Override
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("jornada", rows.one("""
                SELECT j.title AS "titulo", s.started_at AS "comecadaEm"
                FROM student_journeys s JOIN journeys j ON j.id = s.journey_id WHERE s.user_id = :user""", user));
        data.put("trilhas", rows.list("""
                SELECT p.title AS "titulo", e.status AS "situacao", e.started_at AS "comecadaEm",
                  e.completed_at AS "concluidaEm"
                FROM path_enrollments e JOIN learning_paths p ON p.id = e.path_id
                WHERE e.user_id = :user ORDER BY e.started_at""", user));
        data.put("licoes", rows.list("""
                SELECT v.title AS "titulo", g.status AS "situacao", g.best_score AS "melhorNota",
                  g.first_completed_at AS "concluidaEm", g.last_activity_at AS "ultimaAtividadeEm"
                FROM lesson_progress g JOIN LATERAL (
                  -- O título público: o da versão no ar ou, sem ela, o da última que já esteve.
                  SELECT title FROM lesson_versions WHERE lesson_id = g.lesson_id AND published_at IS NOT NULL
                  ORDER BY version DESC LIMIT 1) v ON true
                WHERE g.user_id = :user ORDER BY g.last_activity_at""", user));
        return data;
    }

    /** Matrículas e resumos ficam: dizem quantos começam e terminam cada trilha. */
    @Override
    public void erase(UUID user) {
        jdbc.sql("DELETE FROM student_journeys WHERE user_id = :user").param("user", user).update();
    }
}
