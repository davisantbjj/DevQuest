package br.com.devquest.identity;

import br.com.devquest.identity.AttemptLimiter.Limit;
import br.com.devquest.shared.error.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
class LoginService {

    private final UserRepository users;
    private final Passwords passwords;
    private final AttemptLimiter limiter;

    LoginService(UserRepository users, Passwords passwords, AttemptLimiter limiter) {
        this.users = users;
        this.passwords = passwords;
        this.limiter = limiter;
    }

    /** Quem errou a senha e depois criou outra não precisa esperar para entrar. */
    void forgetFailures(String email, String ip) {
        limiter.reset(pair(email, ip));
    }

    private static Limit pair(String email, String ip) {
        return Limit.of("login-pair", email + " " + ip, 5);
    }

    /** A situação da conta só aparece para quem acerta a senha. */
    User authenticate(String email, String password, String ip) {
        // O par e-mail + IP tem o limite curto: um estranho em outra rede quase não atrapalha o dono.
        Limit pair = pair(email, ip);
        List<Limit> shared = List.of(Limit.of("login-email", email, 50), Limit.of("login-ip", ip, 100));
        limiter.register(List.of(pair, shared.get(0), shared.get(1)));

        User user = users.findByEmail(email).orElse(null);
        if (!passwords.matches(password, user == null ? null : user.passwordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "E-mail ou senha incorretos.");
        }
        limiter.reset(pair);
        limiter.forgive(shared);

        return switch (user.status()) {
            case ACTIVE -> user;
            case PENDING_VERIFICATION -> throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "Confirme seu e-mail antes de entrar.");
            case BLOCKED, DELETED -> throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED",
                    "Esta conta está bloqueada.");
        };
    }
}
