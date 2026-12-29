package br.com.devquest.shared.error;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** Vira 429 com o cabeçalho {@code Retry-After}, em segundos. */
public class TooManyAttemptsException extends ApiException {

    private final Duration retryAfter;

    public TooManyAttemptsException(Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "Muitas tentativas. Espere um pouco e tente de novo.");
        this.retryAfter = retryAfter;
    }

    public long retryAfterSeconds() {
        return Math.max(1, retryAfter.toSeconds());
    }
}
