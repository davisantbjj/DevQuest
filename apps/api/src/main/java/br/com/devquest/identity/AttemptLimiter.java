package br.com.devquest.identity;

import br.com.devquest.shared.error.TooManyAttemptsException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Espera crescente: ao chegar no limite, a próxima tentativa espera 30 segundos, e a espera dobra a cada
 * nova tentativa até 15 minutos. Uma hora sem tentativas zera a contagem.
 */
@Component
class AttemptLimiter {

    private static final long FIRST_WAIT_SECONDS = 30;
    private static final long MAX_WAIT_SECONDS = Duration.ofMinutes(15).toSeconds();

    /** Quantas tentativas uma chave aceita antes da primeira espera. */
    record Limit(String key, int attempts) {

        static Limit of(String scope, String value, int attempts) {
            return new Limit(Sha256.hex((scope + ":" + value).getBytes(StandardCharsets.UTF_8)), attempts);
        }
    }

    private final JdbcClient jdbc;

    AttemptLimiter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Conta a tentativa antes de ela acontecer, para que pedidos simultâneos não furem o limite. Se uma
     * das chaves estiver em espera, nenhuma é contada.
     */
    @Transactional
    public void register(List<Limit> limits) {
        for (Limit limit : limits) {
            int attempts = jdbc.sql("""
                            INSERT INTO attempt_limits AS l (key, attempts, updated_at) VALUES (:key, 1, now())
                            ON CONFLICT (key) DO UPDATE SET
                              attempts = CASE WHEN l.updated_at < now() - interval '1 hour' THEN 1 ELSE l.attempts + 1 END,
                              blocked_until = NULL,
                              updated_at = now()
                            WHERE l.blocked_until IS NULL OR l.blocked_until <= now()
                            RETURNING attempts""")
                    .param("key", limit.key())
                    .query(Integer.class)
                    .optional()
                    .orElseThrow(() -> new TooManyAttemptsException(remainingWait(limit)));
            if (attempts >= limit.attempts()) {
                jdbc.sql("UPDATE attempt_limits SET blocked_until = now() + make_interval(secs => :wait) WHERE key = :key")
                        .param("wait", waitSeconds(attempts - limit.attempts()))
                        .param("key", limit.key())
                        .update();
            }
        }
    }

    /** Desfaz a contagem de uma tentativa que deu certo. */
    @Transactional
    public void forgive(List<Limit> limits) {
        for (Limit limit : limits) {
            jdbc.sql("""
                            UPDATE attempt_limits SET
                              attempts = greatest(attempts - 1, 0),
                              blocked_until = CASE WHEN attempts - 1 < :limit THEN NULL ELSE blocked_until END
                            WHERE key = :key""")
                    .param("limit", limit.attempts())
                    .param("key", limit.key())
                    .update();
        }
    }

    @Transactional
    public void reset(Limit limit) {
        jdbc.sql("DELETE FROM attempt_limits WHERE key = :key").param("key", limit.key()).update();
    }

    @Scheduled(cron = "0 15 * * * *")
    public void deleteOld() {
        jdbc.sql("DELETE FROM attempt_limits WHERE updated_at < now() - interval '1 hour'").update();
    }

    static long waitSeconds(int attemptsOverLimit) {
        return Math.min(MAX_WAIT_SECONDS, FIRST_WAIT_SECONDS << Math.min(attemptsOverLimit, 10));
    }

    private Duration remainingWait(Limit limit) {
        return jdbc.sql("SELECT ceil(extract(epoch FROM blocked_until - now()))::bigint FROM attempt_limits WHERE key = :key")
                .param("key", limit.key())
                .query(Long.class)
                .optional()
                .map(Duration::ofSeconds)
                .orElse(Duration.ZERO);
    }
}
