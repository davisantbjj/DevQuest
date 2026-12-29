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

    private final JdbcClient jdbc;
    private final StudentTimezones timezones;

    Streaks(JdbcClient jdbc, StudentTimezones timezones) {
        this.jdbc = jdbc;
        this.timezones = timezones;
    }

    /** O dia do aluno naquele momento. */
    LocalDate day(UUID user, Instant at) {
        return at.atZone(timezones.of(user)).toLocalDate();
    }

    Streak of(UUID user) {
        return read(user, "");
    }

    /** Uma lição concluída, nova ou refeita, conta o dia. Segura a linha do aluno até o fim da transação. */
    void lessonCompleted(UUID user, Instant at) {
        LocalDate day = day(user, at);
        jdbc.sql("""
                        INSERT INTO daily_activity AS d (user_id, activity_date, lessons_completed)
                        VALUES (:user, :day, 1)
                        ON CONFLICT (user_id, activity_date) DO UPDATE SET lessons_completed = d.lessons_completed + 1""")
                .param("user", user)
                .param("day", day)
                .update();
        jdbc.sql("INSERT INTO student_stats (user_id) VALUES (:user) ON CONFLICT DO NOTHING").param("user", user).update();
        Streak streak = read(user, " FOR UPDATE").studied(day);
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
