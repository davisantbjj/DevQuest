package br.com.devquest.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Links de confirmação de e-mail: valem 24 horas e uma vez só. O banco guarda apenas o hash. */
@Repository
class VerificationTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;

    VerificationTokens(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Devolve o token em texto, que só existe no e-mail enviado. */
    String issue(UUID userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.sql("""
                        INSERT INTO user_tokens (user_id, purpose, token_hash, expires_at)
                        VALUES (:userId, 'EMAIL_VERIFICATION', :hash, now() + interval '24 hours')""")
                .param("userId", userId)
                .param("hash", hash(token))
                .update();
        return token;
    }

    /** Usa o token em um único comando: de dois cliques simultâneos, só um passa. */
    Optional<UUID> consume(String token) {
        return jdbc.sql("""
                        UPDATE user_tokens SET used_at = now()
                        WHERE token_hash = :hash AND purpose = 'EMAIL_VERIFICATION'
                          AND used_at IS NULL AND expires_at > now()
                        RETURNING user_id""")
                .param("hash", hash(token))
                .query(UUID.class)
                .optional();
    }

    void revokeAll(UUID userId) {
        jdbc.sql("""
                        UPDATE user_tokens SET used_at = now()
                        WHERE user_id = :userId AND purpose = 'EMAIL_VERIFICATION' AND used_at IS NULL""")
                .param("userId", userId)
                .update();
    }

    private static String hash(String token) {
        return Sha256.hex(token.getBytes(StandardCharsets.UTF_8));
    }
}
