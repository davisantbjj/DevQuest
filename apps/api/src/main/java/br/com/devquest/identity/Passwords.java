package br.com.devquest.identity;

import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** Hash de senha com Argon2id, nos parâmetros mínimos da OWASP (19 MiB, 2 passagens). */
@Component
class Passwords {

    static final int MIN_LENGTH = 10;
    static final int MAX_LENGTH = 128;

    private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);

    /** Cada cálculo ocupa 19 MiB: sem este limite, muitos logins juntos esgotariam a memória. */
    private final Semaphore slots = new Semaphore(Math.max(2, Runtime.getRuntime().availableProcessors()));

    private final String unusedHash = encoder.encode("conta inexistente");

    String hash(String password) {
        return withSlot(() -> encoder.encode(password));
    }

    /** Com hash nulo faz a mesma conta e responde não: o tempo não revela se o e-mail existe. */
    boolean matches(String password, String hash) {
        boolean matches = withSlot(() -> encoder.matches(password, hash == null ? unusedHash : hash));
        return matches && hash != null;
    }

    private <T> T withSlot(Supplier<T> work) {
        slots.acquireUninterruptibly();
        try {
            return work.get();
        } finally {
            slots.release();
        }
    }
}
