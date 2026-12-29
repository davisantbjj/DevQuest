package br.com.devquest.gamification;

import br.com.devquest.identity.StudentTimezones;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Guarda os dias estudados e a sequência de cada aluno. */
@Service
class Streaks {

    private static final int REVIEWS_FOR_A_DAY = 5;

    private final JdbcClient jdbc;
    private final StudentTimezones timezones;

    Streaks(JdbcClient jdbc, StudentTimezones timezones) {
        this.jdbc = jdbc;
        this.timezones = timezones;
    }

    /** O dia do aluno naquele momento. */
    LocalDate day(UUID user, Instant at) {
        return timezones.day(user, at);
    }

    Streak of(UUID user) {
        return read(user, "");
    }

    /**
     * Segura a linha do aluno até o fim da transação. Tudo o que rende XP ou conta o dia começa por aqui, para dois
     * pedidos simultâneos esperarem um pelo outro em vez de se travarem.
     */
    void hold(UUID user) {
        jdbc.sql("INSERT INTO student_stats (user_id) VALUES (:user) ON CONFLICT DO NOTHING").param("user", user).update();
        read(user, " FOR UPDATE");
    }

    /** Uma lição concluída, nova ou refeita, conta o dia. */
    void lessonCompleted(UUID user, Instant at) {
        LocalDate day = day(user, at);
        count(user, day, "lessons_completed");
        studied(user, day);
    }

    /** O dia só conta a partir da quinta questão revisada. */
    void reviewDone(UUID user, Instant at) {
        LocalDate day = day(user, at);
        if (count(user, day, "reviews_done") >= REVIEWS_FOR_A_DAY) {
            studied(user, day);
        }
    }

    private int count(UUID user, LocalDate day, String activity) {
        return jdbc.sql("""
                        INSERT INTO daily_activity AS d (user_id, activity_date, %1$s) VALUES (:user, :day, 1)
                        ON CONFLICT (user_id, activity_date) DO UPDATE SET %1$s = d.%1$s + 1
                        RETURNING %1$s""".formatted(activity))
                .param("user", user)
                .param("day", day)
                .query(Integer.class).single();
    }

    private void studied(UUID user, LocalDate day) {
        Streak streak = of(user).studied(day);
        jdbc.sql("""
                        UPDATE student_stats
                        SET current_streak = :current, longest_streak = :longest, last_activity_date = :day
                        WHERE user_id = :user""")
                .param("current", streak.current())
                .param("longest", streak.longest())
                .param("day", streak.lastDay())
                .param("user", user)
                .update();
    }

    private Streak read(UUID user, String lock) {
        return jdbc.sql("""
                        SELECT current_streak, longest_streak, last_activity_date FROM student_stats
                        WHERE user_id = :user""" + lock)
                .param("user", user)
                .query((row, number) -> new Streak(row.getInt("current_streak"), row.getInt("longest_streak"),
                        row.getObject("last_activity_date", LocalDate.class)))
                .optional().orElse(Streak.NONE);
    }
}
