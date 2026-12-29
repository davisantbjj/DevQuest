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

/** A V08 monta os dias e as sequências de quem já estudava antes dela. */
@IntegrationTest
class HistoryMigrationTest {

    private static final String SCHEMA = "antes_da_v08";
    private static final String STREAKER = "00000000-0000-0000-0000-000000000001";
    private static final String TOKYO = "00000000-0000-0000-0000-000000000002";
    private static final String UNKNOWN_ZONE = "00000000-0000-0000-0000-000000000003";

    @Autowired
    private DataSource database;

    @Test
    void preencheDiasESequenciasPeloHistorico() throws SQLException {
        flyway().target("07").load().migrate();
        try (Connection connection = database.getConnection(); Statement sql = connection.createStatement()) {
            connection.setAutoCommit(false);
            sql.execute("SET LOCAL search_path = " + SCHEMA);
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

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(database).schemas(SCHEMA);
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
            sql.execute("SET LOCAL search_path = " + SCHEMA);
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
