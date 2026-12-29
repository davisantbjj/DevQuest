package br.com.devquest.gamification;

import java.time.Instant;
import java.time.OffsetDateTime;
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
 * O livro-razão de XP: cada ganho é uma linha que nunca muda, e o total anda junto, na mesma transação. A chave de cada
 * linha é única por aluno; é ela que impede pagar duas vezes.
 */
@Service
public class Rewards {

    private static final int PERFECT_BONUS = 10;

    private final JdbcClient jdbc;

    Rewards(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public enum XpSource {
        LESSON,
        LESSON_BONUS,
        MISSION,
        ADJUSTMENT
    }

    public record XpEntry(int amount, XpSource source, String reason, Instant createdAt) {
    }

    /** @param xpForNextLevel null no último nível */
    public record Stats(int totalXp, int level, String levelTitle, int xpForCurrentLevel, Integer xpForNextLevel,
            int currentStreak, int longestStreak, boolean studiedToday) {
    }

    /**
     * Paga a lição uma vez só, mesmo que ela ganhe uma versão nova. Quem não levou o bônus na primeira não o ganha ao
     * refazer. Uma lição que vale 0 não paga nada, nem o bônus.
     *
     * @param session a passagem que rendeu o XP
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lessonCompleted(UUID user, UUID lesson, UUID session, int xp, boolean perfect) {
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

    /** Nível e sequência ficam no valor inicial até a parte 8. */
    public Stats stats(UUID user) {
        int total = jdbc.sql("SELECT total_xp FROM student_stats WHERE user_id = :user").param("user", user)
                .query(Integer.class).optional().orElse(0);
        return new Stats(total, 1, "Iniciante", 0, null, 0, 0, false);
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
