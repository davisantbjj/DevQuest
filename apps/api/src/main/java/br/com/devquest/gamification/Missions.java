package br.com.devquest.gamification;

import br.com.devquest.identity.StudentTimezones;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Missões do dia e da semana, no fuso do aluno. O progresso sai sempre de daily_activity, então recalcular não conta
 * nada duas vezes. Quem paga é {@link Rewards}.
 */
@Service
public class Missions {

    private static final String CURRENT = """
            u.user_id = :user AND u.period_start = CASE t.period WHEN 'DAILY' THEN CAST(:day AS date)
              ELSE CAST(:monday AS date) END""";

    private final JdbcClient jdbc;
    private final StudentTimezones timezones;
    private final StudyTotals totals;

    Missions(JdbcClient jdbc, StudentTimezones timezones, StudyTotals totals) {
        this.jdbc = jdbc;
        this.timezones = timezones;
        this.totals = totals;
    }

    public enum Period {
        DAILY,
        WEEKLY;

        private LocalDate end(LocalDate start) {
            return this == DAILY ? start.plusDays(1) : start.plusWeeks(1);
        }
    }

    /**
     * @param progress nunca passa de target
     * @param endsAt quando o dia ou a semana do aluno vira
     * @param completedAt null enquanto não foi cumprida
     */
    public record Mission(UUID id, String title, Period period, int progress, int target, int xpReward, Instant endsAt,
            Instant completedAt) {
    }

    record Completed(UUID id, String title, int xpReward) {
    }

    /**
     * Cria as missões que faltam no período, atualiza o progresso e devolve as que acabaram de ser cumpridas. Quem chama
     * já segura a linha do aluno.
     */
    List<Completed> advance(UUID user, Instant at) {
        LocalDate day = timezones.day(user, at);
        create(user, day);
        return jdbc.sql("""
                        UPDATE user_missions m SET progress = least(m.target, done.amount),
                          completed_at = CASE WHEN done.amount >= m.target THEN CAST(:at AS timestamptz) END
                        FROM (
                          SELECT u.id, t.title, coalesce(sum(CASE t.metric WHEN 'REVIEWS_DONE' THEN d.reviews_done
                            ELSE d.lessons_completed END), 0) AS amount
                          FROM user_missions u JOIN mission_templates t ON t.id = u.template_id
                          LEFT JOIN daily_activity d ON d.user_id = u.user_id AND d.activity_date
                            BETWEEN u.period_start AND u.period_start + CASE t.period WHEN 'DAILY' THEN 0 ELSE 6 END
                          WHERE %s AND u.completed_at IS NULL GROUP BY u.id, t.title
                        ) done
                        WHERE m.id = done.id AND m.progress <> least(m.target, done.amount)
                        RETURNING m.id, done.title, m.xp_reward, m.completed_at IS NOT NULL AS completed"""
                        .formatted(CURRENT))
                .param("user", user)
                .param("day", day)
                .param("monday", monday(day))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query((row, number) -> row.getBoolean("completed")
                        ? List.of(new Completed(row.getObject("id", UUID.class), row.getString("title"),
                                row.getInt("xp_reward")))
                        : List.<Completed>of())
                .list().stream().flatMap(List::stream).toList();
    }

    List<Mission> current(UUID user, Instant now) {
        LocalDate day = timezones.day(user, now);
        return read(user, CURRENT, jdbc -> jdbc.param("day", day).param("monday", monday(day)));
    }

    /** @param at a hora exata gravada na conclusão da lição ou na revisão */
    List<Mission> completedAt(UUID user, Instant at) {
        return read(user, "u.user_id = :user AND u.completed_at = :at",
                jdbc -> jdbc.param("at", at.atOffset(ZoneOffset.UTC)));
    }

    /**
     * Uma missão diária de revisão só é criada se houver questões para cumpri-la: as já revisadas hoje mais as que
     * faltam.
     */
    private void create(UUID user, LocalDate day) {
        jdbc.sql("""
                        INSERT INTO user_missions (user_id, template_id, period_start, target, xp_reward)
                        SELECT :user, t.id, CASE t.period WHEN 'DAILY' THEN CAST(:day AS date)
                          ELSE CAST(:monday AS date) END, t.target, t.xp_reward
                        FROM mission_templates t
                        WHERE t.active AND (t.period <> 'DAILY' OR t.metric <> 'REVIEWS_DONE' OR t.target <= :due
                          + coalesce((SELECT reviews_done FROM daily_activity
                                      WHERE user_id = :user AND activity_date = :day), 0))
                        ORDER BY t.id ON CONFLICT DO NOTHING""")
                .param("user", user)
                .param("day", day)
                .param("monday", monday(day))
                .param("due", totals.reviewsDue(user, day))
                .update();
    }

    private List<Mission> read(UUID user, String filter,
            UnaryOperator<JdbcClient.StatementSpec> params) {
        ZoneId zone = timezones.of(user);
        return params.apply(jdbc.sql("""
                        SELECT u.*, t.title, t.period FROM user_missions u
                        JOIN mission_templates t ON t.id = u.template_id
                        WHERE %s ORDER BY t.period, t.metric, t.target, t.id""".formatted(filter))
                .param("user", user))
                .query((row, number) -> mission(row, zone)).list();
    }

    private static Mission mission(ResultSet row, ZoneId zone) throws SQLException {
        Period period = Period.valueOf(row.getString("period"));
        LocalDate end = period.end(row.getObject("period_start", LocalDate.class));
        OffsetDateTime completed = row.getObject("completed_at", OffsetDateTime.class);
        return new Mission(row.getObject("id", UUID.class), row.getString("title"), period, row.getInt("progress"),
                row.getInt("target"), row.getInt("xp_reward"), end.atStartOfDay(zone).toInstant(),
                completed == null ? null : completed.toInstant());
    }

    private static LocalDate monday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
