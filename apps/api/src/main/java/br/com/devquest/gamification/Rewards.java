package br.com.devquest.gamification;

import br.com.devquest.gamification.Achievements.Achievement;
import br.com.devquest.gamification.Levels.Level;
import br.com.devquest.gamification.Missions.Mission;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * O que o aluno ganha ao concluir uma lição ou revisar. O livro-razão de XP guarda cada ganho em uma linha que nunca muda, e
 * o total anda junto, na mesma transação. A chave de cada linha é única por aluno; é ela que impede pagar duas vezes.
 */
@Service
public class Rewards {

    private static final int PERFECT_BONUS = 10;

    private final JdbcClient jdbc;
    private final Levels levels;
    private final Streaks streaks;
    private final Missions missions;
    private final Achievements achievements;

    Rewards(JdbcClient jdbc, Levels levels, Streaks streaks, Missions missions,
            Achievements achievements) {
        this.jdbc = jdbc;
        this.levels = levels;
        this.streaks = streaks;
        this.missions = missions;
        this.achievements = achievements;
    }

    public enum XpSource {
        LESSON,
        LESSON_BONUS,
        MISSION,
        ADJUSTMENT
    }

    public record XpEntry(int amount, XpSource source, String reason, Instant createdAt) {
    }

    /**
     * @param xpForCurrentLevel o XP total que abriu o nível atual
     * @param xpForNextLevel o XP total que abre o próximo; null no último nível
     * @param currentStreak 0 se o aluno não estudou ontem nem hoje
     */
    public record Stats(int totalXp, int level, String levelTitle, int xpForCurrentLevel, Integer xpForNextLevel,
            int currentStreak, int longestStreak, boolean studiedToday) {
    }

    /**
     * @param session a passagem que terminou
     * @param xp quanto a lição vale
     * @param first a primeira vez que o aluno conclui a lição; só ela paga XP
     * @param perfect tudo certo na primeira tentativa
     * @param at a hora exata gravada na conclusão
     */
    public record LessonCompletion(UUID user, UUID lesson, UUID session, int xp, boolean first, boolean perfect,
            Instant at) {
    }

    /** O que mudou com uma conclusão. O XP das missões não entra no da lição. */
    public record Milestones(boolean leveledUp, List<Achievement> achievements, List<Mission> missions) {
    }

    /** Refazer uma lição não paga, mas conta o dia. As conquistas vêm por último, porque medem o resto. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lessonCompleted(LessonCompletion done) {
        streaks.hold(done.user());
        if (done.first()) {
            payLesson(done.user(), done.lesson(), done.session(), done.xp(), done.perfect());
        }
        streaks.lessonCompleted(done.user(), done.at());
        payMissions(done.user(), done.at());
        achievements.unlock(done.user(), done.at());
    }

    /** Uma questão revisada. Não paga XP por si: ele vem das missões. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reviewDone(UUID user, Instant at) {
        streaks.hold(user);
        streaks.reviewDone(user, at);
        payMissions(user, at);
        achievements.unlock(user, at);
    }

    /** As do dia e as da semana. Cria as que faltam e entrega o que já foi cumprido no período. */
    @Transactional
    public List<Mission> missions(UUID user, Instant now) {
        streaks.hold(user);
        payMissions(user, now);
        return missions.current(user, now);
    }

    public List<Mission> completedMissions(UUID user, Instant at) {
        return missions.completedAt(user, at);
    }

    private void payMissions(UUID user, Instant at) {
        for (Missions.Completed mission : missions.advance(user, at)) {
            pay(user, mission.xpReward(), XpSource.MISSION, mission.id(), "Missão: " + mission.title(),
                    "mission:" + mission.id());
        }
    }

    /** Vale também para uma conclusão antiga, repetida pelo navegador: o XP dela entrou no livro na mesma hora. */
    public Milestones milestones(UUID user, Instant at) {
        int before = totalUntil(user, at, "<");
        int after = totalUntil(user, at, "<=");
        return new Milestones(levels.at(after).number() > levels.at(before).number(),
                achievements.unlockedAt(user, at), completedMissions(user, at));
    }

    private int totalUntil(UUID user, Instant at, String comparison) {
        return jdbc.sql("SELECT coalesce(sum(amount), 0) FROM xp_transactions WHERE user_id = :user AND created_at "
                        + comparison + " :at")
                .param("user", user)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(Integer.class).single();
    }

    /**
     * Paga a lição uma vez só, mesmo que ela ganhe uma versão nova. Quem não levou o bônus na primeira não o ganha ao
     * refazer. Uma lição que vale 0 não paga nada, nem o bônus.
     *
     * @param session a passagem que rendeu o XP
     */
    private void payLesson(UUID user, UUID lesson, UUID session, int xp, boolean perfect) {
        if (xp == 0) {
            return;
        }
        boolean paid = pay(user, xp, XpSource.LESSON, session, "Lição concluída", "lesson:" + lesson);
        if (paid && perfect) {
            pay(user, PERFECT_BONUS, XpSource.LESSON_BONUS, session, "Tudo certo na primeira tentativa",
                    "lesson:" + lesson + ":bonus");
        }
    }

    /** O que uma passagem rendeu. */
    public List<XpEntry> earnedIn(UUID session) {
        return jdbc.sql("""
                        SELECT amount, source_type AS source, reason, created_at FROM xp_transactions
                        WHERE source_id = :session AND source_type IN ('LESSON', 'LESSON_BONUS')
                        ORDER BY source_type""")
                .param("session", session)
                .query((row, number) -> new XpEntry(row.getInt("amount"), XpSource.valueOf(row.getString("source")),
                        row.getString("reason"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    /** O total de cada passagem; a que não rendeu nada fica de fora. */
    public Map<UUID, Integer> earnedIn(UUID user, Collection<UUID> sessions) {
        Map<UUID, Integer> result = new HashMap<>();
        if (!sessions.isEmpty()) {
            jdbc.sql("""
                            SELECT source_id, sum(amount) AS amount FROM xp_transactions
                            WHERE user_id = :user AND source_id IN (:sessions)
                              AND source_type IN ('LESSON', 'LESSON_BONUS')
                            GROUP BY source_id""")
                    .param("user", user)
                    .param("sessions", sessions)
                    .query(row -> {
                        result.put(row.getObject("source_id", UUID.class), row.getInt("amount"));
                    });
        }
        return result;
    }

    public Stats stats(UUID user, Instant now) {
        int total = jdbc.sql("SELECT total_xp FROM student_stats WHERE user_id = :user").param("user", user)
                .query(Integer.class).optional().orElse(0);
        Level level = levels.at(total);
        Streak streak = streaks.of(user);
        LocalDate today = streaks.day(user, now);
        return new Stats(total, level.number(), level.title(), level.xpRequired(), level.xpForNext(),
                streak.on(today), streak.longest(), streak.studiedOn(today));
    }

    private boolean pay(UUID user, int amount, XpSource source, UUID sourceId, String reason, String key) {
        int inserted = jdbc.sql("""
                        INSERT INTO xp_transactions (user_id, amount, source_type, source_id, reason, idempotency_key)
                        VALUES (:user, :amount, :type, :source, :reason, :key)
                        ON CONFLICT (user_id, idempotency_key) DO NOTHING""")
                .param("user", user)
                .param("amount", amount)
                .param("type", source.name())
                .param("source", sourceId)
                .param("reason", reason)
                .param("key", key)
                .update();
        if (inserted == 0) {
            return false;
        }
        jdbc.sql("""
                        INSERT INTO student_stats AS s (user_id, total_xp) VALUES (:user, :amount)
                        ON CONFLICT (user_id) DO UPDATE SET total_xp = s.total_xp + excluded.total_xp""")
                .param("user", user)
                .param("amount", amount)
                .update();
        return true;
    }
}
