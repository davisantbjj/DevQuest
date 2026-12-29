package br.com.devquest.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.devquest.IntegrationTest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** A V08 monta os dias e as sequências de quem já estudava antes dela; a V09, a revisão do que já tinha sido errado. */
@IntegrationTest
class HistoryMigrationTest {

    private static final String QUESTION = "00000000-0000-0000-0000-00000000000a";
    private static final String STREAKER = "00000000-0000-0000-0000-000000000001";
    private static final String TOKYO = "00000000-0000-0000-0000-000000000002";
    private static final String UNKNOWN_ZONE = "00000000-0000-0000-0000-000000000003";

    @Autowired
    private DataSource database;

    private String schema;

    @Test
    void preencheDiasESequenciasPeloHistorico() throws SQLException {
        schema = "antes_da_v08";
        flyway().target("07").load().migrate();
        try (Connection connection = database.getConnection(); Statement sql = connection.createStatement()) {
            connection.setAutoCommit(false);
            sql.execute("SET LOCAL search_path = " + schema);
            for (String user : List.of(STREAKER, TOKYO, UNKNOWN_ZONE)) {
                sql.execute("INSERT INTO users (id, name, email) VALUES ('" + user + "', 'Ana', '" + user + "@x.com')");
            }
            // Sem conferir as outras chaves estrangeiras: só as passagens importam aqui.
            sql.execute("SET LOCAL session_replication_role = replica");
            sql.execute("INSERT INTO student_stats VALUES ('" + STREAKER + "', 90)");
            sql.execute(profile(TOKYO, "Asia/Tokyo"));
            sql.execute(profile(UNKNOWN_ZONE, "Nao/Existe"));
            for (String at : List.of("2026-12-01T12:00Z", "2026-12-02T12:00Z", "2026-12-03T12:00Z",
                    "2026-12-10T12:00Z", "2026-12-12T02:59Z", "2026-12-12T03:01Z")) {
                sql.execute(session(STREAKER, "'" + at + "'"));
            }
            sql.execute(session(STREAKER, "NULL"));
            for (String user : List.of(TOKYO, UNKNOWN_ZONE)) {
                sql.execute(session(user, "'2026-12-12T02:59Z'"));
            }
            connection.commit();
        }
        flyway().target("08").load().migrate();
        assertThat(rows("""
                SELECT concat_ws(' ', right(user_id::text, 1), total_xp, current_streak, longest_streak, last_activity_date)
                FROM student_stats ORDER BY user_id""")).containsExactly(
                "1 90 3 3 2026-12-12", "2 0 1 1 2026-12-12", "3 0 1 1 2026-12-11");
        assertThat(rows("SELECT activity_date || ' ' || lessons_completed FROM daily_activity WHERE user_id = '"
                + STREAKER + "' ORDER BY activity_date")).containsExactly("2026-12-01 1", "2026-12-02 1",
                "2026-12-03 1", "2026-12-10 1", "2026-12-11 1", "2026-12-12 1");
    }

    @Test
    void oQueFoiErradoDePrimeiraJaEntraNaRevisao() throws SQLException {
        schema = "antes_da_v09";
        flyway().target("08").load().migrate();
        try (Connection connection = database.getConnection(); Statement sql = connection.createStatement()) {
            connection.setAutoCommit(false);
            sql.execute("SET LOCAL search_path = " + schema);
            sql.execute("SET LOCAL session_replication_role = replica");
            sql.execute("INSERT INTO lessons (id, unit_id, position) VALUES ('" + QUESTION + "', '" + QUESTION + "', 1)");
            for (String user : List.of(STREAKER, TOKYO)) {
                sql.execute("INSERT INTO users (id, name, email) VALUES ('" + user + "', 'Ana', '" + user + "@x.com')");
            }
            sql.execute(profile(TOKYO, "Asia/Tokyo"));
            for (String key : List.of(QUESTION, STREAKER)) {
                sql.execute("INSERT INTO questions (id, lesson_version_id, question_key, position, type, prompt, body, "
                        + "answer_key, explanation) VALUES ('" + key + "', '" + QUESTION + "', '" + key
                        + "', 1, 'SINGLE_CHOICE', '', '{}', '{}', '')");
            }
            for (String user : List.of(STREAKER, TOKYO)) {
                sql.execute("INSERT INTO lesson_sessions (id, user_id, lesson_id, lesson_version_id) VALUES ('" + user
                        + "', '" + user + "', '" + QUESTION + "', '" + QUESTION + "')");
                sql.execute(attempt(user, QUESTION, 1, false));
                sql.execute(attempt(user, QUESTION, 2, false));
            }
            // Acertou de primeira: não entra.
            sql.execute(attempt(STREAKER, STREAKER, 1, true));
            connection.commit();
        }
        flyway().target("09").load().migrate();
        assertThat(rows("""
                SELECT concat_ws(' ', right(user_id::text, 1), right(question_key::text, 1), interval_days, due_on)
                FROM review_items ORDER BY user_id""")).containsExactly("1 a 1 2026-12-12", "2 a 1 2026-12-13");
    }

    private static String attempt(String session, String question, int number, boolean correct) {
        return "INSERT INTO question_attempts (session_id, lesson_version_id, question_id, attempt_number, "
                + "client_attempt_id, answer, is_correct, attempted_at) VALUES ('" + session + "', '" + QUESTION + "', '"
                + question + "', " + number + ", gen_random_uuid(), '{}', " + correct + ", '2026-12-12T02:59Z')";
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(database).schemas(schema);
    }

    private static String profile(String user, String timezone) {
        return "INSERT INTO student_profiles (user_id, experience_level, starting_point, timezone) VALUES ('" + user
                + "', 'BEGINNER', 'FROM_SCRATCH', '" + timezone + "')";
    }

    private static String session(String user, String completedAt) {
        return "INSERT INTO lesson_sessions (user_id, lesson_id, lesson_version_id, started_at, completed_at, score) "
                + "SELECT '" + user + "', gen_random_uuid(), gen_random_uuid(), '2026-12-01', at, "
                + "CASE WHEN at IS NOT NULL THEN 100 END FROM (SELECT " + completedAt + "::timestamptz AS at) t";
    }

    private List<String> rows(String query) throws SQLException {
        List<String> result = new ArrayList<>();
        try (Connection connection = database.getConnection(); Statement sql = connection.createStatement()) {
            connection.setAutoCommit(false);
            sql.execute("SET LOCAL search_path = " + schema);
            try (ResultSet row = sql.executeQuery(query)) {
                while (row.next()) {
                    result.add(row.getString(1));
                }
            }
            connection.rollback();
        }
        return result;
    }
}
