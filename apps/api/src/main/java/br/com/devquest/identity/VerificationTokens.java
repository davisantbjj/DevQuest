package br.com.devquest.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tokens dos links enviados por e-mail: vencem e valem uma vez só. O banco guarda apenas o hash. */
@Repository
class VerificationTokens {

    enum Purpose {
        EMAIL_VERIFICATION(Duration.ofHours(24)),
        PASSWORD_RESET(Duration.ofMinutes(30));

        private final Duration validity;

        Purpose(Duration validity) {
            this.validity = validity;
        }
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;

    VerificationTokens(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Devolve o token em texto, que só existe no e-mail enviado. */
    String issue(UUID userId, Purpose purpose) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.sql("""
                        INSERT INTO user_tokens (user_id, purpose, token_hash, expires_at)
                        VALUES (:userId, :purpose, :hash, now() + make_interval(secs => :seconds))""")
                .param("userId", userId)
                .param("purpose", purpose.name())
                .param("seconds", purpose.validity.toSeconds())
                .param("hash", hash(token))
                .update();
        return token;
    }

    /** Só consulta. Quem for usar o token precisa chamar {@link #consume}. */
    boolean isValid(String token, Purpose purpose) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT FROM user_tokens WHERE token_hash = :hash AND purpose = :purpose
                          AND used_at IS NULL AND expires_at > now())""")
                .param("hash", hash(token))
                .param("purpose", purpose.name())
                .query(Boolean.class)
                .single();
    }

    /** Usa o token em um único comando: de dois cliques simultâneos, só um passa. */
    Optional<UUID> consume(String token, Purpose purpose) {
        return jdbc.sql("""
                        UPDATE user_tokens SET used_at = now()
                        WHERE token_hash = :hash AND purpose = :purpose
                          AND used_at IS NULL AND expires_at > now()
                        RETURNING user_id""")
                .param("hash", hash(token))
                .param("purpose", purpose.name())
                .query(UUID.class)
                .optional();
    }

    void revokeAll(UUID userId, Purpose purpose) {
        jdbc.sql("""
                        UPDATE user_tokens SET used_at = now()
                        WHERE user_id = :userId AND purpose = :purpose AND used_at IS NULL""")
                .param("userId", userId)
                .param("purpose", purpose.name())
                .update();
    }

    private static String hash(String token) {
        return Sha256.hex(token.getBytes(StandardCharsets.UTF_8));
    }
}
