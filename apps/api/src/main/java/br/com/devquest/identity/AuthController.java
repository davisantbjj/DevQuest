package br.com.devquest.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(AuthController.BASE)
class AuthController {

    static final String BASE = "/api/v1/auth";

    private static final String REQUIRED_PASSWORD = "Digite sua senha.";

    private final AccountService accounts;
    private final LoginService logins;
    private final Sessions sessions;
    private final MeController me;
    private final IdentityProperties properties;

    AuthController(AccountService accounts, LoginService logins, Sessions sessions, MeController me,
            IdentityProperties properties) {
        this.accounts = accounts;
        this.logins = logins;
        this.sessions = sessions;
        this.me = me;
        this.properties = properties;
    }

    record RegisterRequest(
            @PersonName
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

    record PasswordResetRequest(
            @NotNull @Size(min = 1, max = 200) String token,

            @NotNull(message = "Crie uma senha.")
            @Size(min = Passwords.MIN_LENGTH, max = Passwords.MAX_LENGTH,
                    message = "A senha precisa ter de 10 a 128 caracteres.")
            String newPassword) {

        @Override
        public String toString() {
            return "PasswordResetRequest[***]";
        }
    }

    /** Formas de entrar além do e-mail e senha. */
    record Providers(boolean google) {
    }

    record TokenRequest(@NotNull @Size(min = 1, max = 200) String token) {
    }

    /** O filtro de CSRF grava o cookie em toda resposta; este endereço só dá um motivo para pedi-lo. */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf() {
    }

    @GetMapping("/providers")
    Providers providers() {
        return new Providers(properties.google().enabled());
    }

    /** Com a credencial configurada, os filtros de {@link GoogleLogin} respondem antes de chegar aqui. */
    @GetMapping({GoogleLogin.START, GoogleLogin.CALLBACK})
    ResponseEntity<Void> googleUnavailable() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(GoogleLogin.failurePage(properties, "google-indisponivel")).build();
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

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutAll(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        sessions.closeAll(UUID.fromString(authentication.getName()));
        sessions.close(request, response);
    }

    @PostMapping("/password-reset-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void requestPasswordReset(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
        accounts.requestPasswordReset(body.email(), request.getRemoteAddr());
    }

    @PostMapping("/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody PasswordResetRequest body, HttpServletRequest request) {
        User user = accounts.resetPassword(body.token(), body.newPassword());
        sessions.closeAll(user.id());
        logins.forgetFailures(user.email(), request.getRemoteAddr());
    }
}
