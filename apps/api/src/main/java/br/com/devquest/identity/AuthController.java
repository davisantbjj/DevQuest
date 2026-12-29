package br.com.devquest.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private static final String REQUIRED_PASSWORD = "Digite sua senha.";

    private final AccountService accounts;
    private final LoginService logins;
    private final Sessions sessions;
    private final MeController me;

    AuthController(AccountService accounts, LoginService logins, Sessions sessions, MeController me) {
        this.accounts = accounts;
        this.logins = logins;
        this.sessions = sessions;
        this.me = me;
    }

    record RegisterRequest(
            @NotNull(message = "Digite seu nome.")
            @Size(min = 2, max = 120, message = "O nome precisa ter de 2 a 120 letras.")
            @Pattern(regexp = "\\P{Cntrl}*", message = "O nome tem um caractere inválido.")
            String name,

            @NotNull(message = Emails.INVALID)
            @Size(max = Emails.MAX_LENGTH, message = Emails.INVALID)
            @Pattern(regexp = Emails.PATTERN, message = Emails.INVALID)
            String email,

            @NotNull(message = "Crie uma senha.")
            @Size(min = Passwords.MIN_LENGTH, max = Passwords.MAX_LENGTH,
                    message = "A senha precisa ter de 10 a 128 caracteres.")
            String password,

            @NotNull(message = "Aceite os termos e a política de privacidade.")
            @Size(min = 2, max = 2, message = "Aceite os termos e a política de privacidade.")
            List<@NotNull @Valid Consent> consents) {

        RegisterRequest {
            name = name == null ? null : name.strip();
            email = Emails.normalize(email);
        }

        @Override
        public String toString() {
            return "RegisterRequest[***]";
        }
    }

    record LoginRequest(
            @NotNull(message = Emails.INVALID)
            @Size(max = Emails.MAX_LENGTH, message = Emails.INVALID)
            @Pattern(regexp = Emails.PATTERN, message = Emails.INVALID)
            String email,

            @NotNull(message = REQUIRED_PASSWORD)
            @Size(min = 1, max = Passwords.MAX_LENGTH, message = REQUIRED_PASSWORD)
            String password) {

        LoginRequest {
            email = Emails.normalize(email);
        }

        @Override
        public String toString() {
            return "LoginRequest[***]";
        }
    }

    record EmailRequest(
            @NotNull(message = Emails.INVALID)
            @Size(max = Emails.MAX_LENGTH, message = Emails.INVALID)
            @Pattern(regexp = Emails.PATTERN, message = Emails.INVALID)
            String email) {

        EmailRequest {
            email = Emails.normalize(email);
        }
    }

    record TokenRequest(@NotNull @Size(min = 1, max = 200) String token) {
    }

    /** O filtro de CSRF grava o cookie em toda resposta; este endereço só dá um motivo para pedi-lo. */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf() {
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
        accounts.register(body.name(), body.email(), body.password(), body.consents(), request.getRemoteAddr());
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyEmail(@Valid @RequestBody TokenRequest body) {
        accounts.verifyEmail(body.token());
    }

    @PostMapping("/verification-emails")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resendVerification(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
        accounts.resendVerification(body.email(), request.getRemoteAddr());
    }

    @PostMapping("/login")
    Me login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        User user = logins.authenticate(body.email(), body.password(), request.getRemoteAddr());
        Me current = me.describe(user);
        sessions.open(user.id(), current.roles(), request, response);
        return current;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request, HttpServletResponse response) {
        sessions.close(request, response);
    }
}
