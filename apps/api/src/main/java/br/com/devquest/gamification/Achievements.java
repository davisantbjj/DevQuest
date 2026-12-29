package br.com.devquest.gamification;

import br.com.devquest.gamification.StudyTotals.Totals;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Conquistas: cada uma é entregue uma vez e nunca é tirada. */
@Service
public class Achievements {

    private static final Comparator<Achievement> UNLOCKED_FIRST_THEN_CLOSEST = Comparator
            .comparing(Achievement::unlockedAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(achievement -> -(double) achievement.progress() / achievement.threshold())
            .thenComparing(Achievement::threshold)
            .thenComparing(Achievement::title);

    private final JdbcClient jdbc;
    private final StudyTotals totals;
    private final Streaks streaks;

    Achievements(JdbcClient jdbc, StudyTotals totals, Streaks streaks) {
        this.jdbc = jdbc;
        this.totals = totals;
        this.streaks = streaks;
    }

    /**
     * @param unlockedAt null enquanto não foi conquistada
     * @param progress nunca passa de threshold
     */
    public record Achievement(String code, String title, String description, Instant unlockedAt, int progress,
            int threshold) {
    }

    private enum Metric {
        LESSONS_COMPLETED,
        PERFECT_LESSONS,
        PATHS_COMPLETED,
        STREAK_DAYS,
        SKILLS_MASTERED;

        int in(Totals totals, int streak) {
            return switch (this) {
                case LESSONS_COMPLETED -> totals.lessons();
                case PERFECT_LESSONS -> totals.perfectLessons();
                case PATHS_COMPLETED -> totals.paths();
                case STREAK_DAYS -> streak;
                case SKILLS_MASTERED -> totals.masteredSkills();
            };
        }
    }

    private record Goal(UUID id, String code, String title, String description, Metric metric, int threshold,
            Instant unlockedAt) {
    }

    /** Entrega antes o que já foi merecido: uma conquista pode ter sido criada depois do estudo. */
    @Transactional
    public List<Achievement> list(UUID user, Instant now) {
        Totals studied = totals.of(user);
        Streak streak = streaks.of(user);
        unlock(user, now, studied, streak);
        int currentStreak = streak.on(streaks.day(user, now));
        return goals(user).stream()
                .map(goal -> describe(goal, goal.metric().in(studied, currentStreak)))
                .sorted(UNLOCKED_FIRST_THEN_CLOSEST)
                .toList();
    }

    /** Faz parte da transação que conclui a lição, depois de tudo o que as conquistas medem. */
    void unlock(UUID user, Instant at) {
        unlock(user, at, totals.of(user), streaks.of(user));
    }

    /** @param at a hora exata gravada na conclusão */
    List<Achievement> unlockedAt(UUID user, Instant at) {
        return goals(user).stream().filter(goal -> at.equals(goal.unlockedAt()))
                .map(goal -> describe(goal, goal.threshold()))
                .sorted(UNLOCKED_FIRST_THEN_CLOSEST)
                .toList();
    }

    private void unlock(UUID user, Instant at, Totals studied, Streak streak) {
        for (Goal goal : goals(user)) {
            // Vale a maior sequência: quem já chegou lá não perde a conquista ao parar.
            if (goal.unlockedAt() == null && goal.metric().in(studied, streak.longest()) >= goal.threshold()) {
                jdbc.sql("""
                                INSERT INTO user_achievements (user_id, achievement_id, unlocked_at)
                                VALUES (:user, :goal, :at) ON CONFLICT DO NOTHING""")
                        .param("user", user)
                        .param("goal", goal.id())
                        .param("at", at.atOffset(ZoneOffset.UTC))
                        .update();
            }
        }
    }

    private static Achievement describe(Goal goal, int value) {
        int progress = goal.unlockedAt() == null ? Math.min(value, goal.threshold()) : goal.threshold();
        return new Achievement(goal.code(), goal.title(), goal.description(), goal.unlockedAt(), progress,
                goal.threshold());
    }

    /** Uma conquista desativada só aparece para quem já a tem. Sempre na mesma ordem, para duas entregas não se travarem. */
    private List<Goal> goals(UUID user) {
        return jdbc.sql("""
                        SELECT a.id, a.code, a.title, a.description, a.metric, a.threshold, u.unlocked_at
                        FROM achievements a
                        LEFT JOIN user_achievements u ON u.achievement_id = a.id AND u.user_id = :user
                        WHERE a.active OR u.user_id IS NOT NULL ORDER BY a.id""")
                .param("user", user)
                .query((row, number) -> {
                    OffsetDateTime unlocked = row.getObject("unlocked_at", OffsetDateTime.class);
                    return new Goal(row.getObject("id", UUID.class), row.getString("code"), row.getString("title"),
                            row.getString("description"), Metric.valueOf(row.getString("metric")),
                            row.getInt("threshold"), unlocked == null ? null : unlocked.toInstant());
                })
                .list();
    }
}
