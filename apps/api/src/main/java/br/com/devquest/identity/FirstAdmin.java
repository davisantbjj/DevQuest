package br.com.devquest.identity;

import br.com.devquest.identity.VerificationTokens.Purpose;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Cria o primeiro administrador com {@code ADMIN_EMAIL} e {@code ADMIN_PASSWORD}. Se já houver um, não faz nada. */
@Component
class FirstAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdmin.class);

    private final UserRepository users;
    private final VerificationTokens tokens;
    private final Passwords passwords;
    private final JdbcClient jdbc;
    private final IdentityProperties properties;

    FirstAdmin(UserRepository users, VerificationTokens tokens, Passwords passwords, JdbcClient jdbc,
            IdentityProperties properties) {
        this.users = users;
        this.tokens = tokens;
        this.passwords = passwords;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = Emails.normalize(properties.admin().email());
        String password = properties.admin().password();
        if (email.isEmpty()) {
            return;
        }
        // Duas cópias da API subindo juntas não criam dois administradores.
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('devquest.first-admin'))").query().listOfRows();
        if (users.hasAnyAdmin()) {
            return;
        }
        if (!email.matches(Emails.PATTERN) || email.length() > Emails.MAX_LENGTH) {
            throw new IllegalStateException("ADMIN_EMAIL não é um e-mail válido.");
        }
        if (password.length() < Passwords.MIN_LENGTH || password.length() > Passwords.MAX_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD precisa ter de 10 a 128 caracteres.");
        }

        String hash = passwords.hash(password);
        UUID id = users.insertPending("Administrador", email, hash)
                .orElseGet(() -> users.findByEmail(email).orElseThrow().id());
        // Uma conta confirmada mantém a senha do dono. Em uma pendente, qualquer um pode ter escolhido a senha.
        if (users.activate(id)) {
            users.changePassword(id, hash);
            tokens.revokeAll(id, Purpose.EMAIL_VERIFICATION);
        }
        users.addRole(id, Role.STUDENT);
        users.addRole(id, Role.ADMIN);
        log.info("Primeiro administrador criado: usuário {}", id);
    }
}
