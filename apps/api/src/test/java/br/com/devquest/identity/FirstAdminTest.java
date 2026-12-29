package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.devquest.IntegrationTest;
import br.com.devquest.identity.VerificationTokens.Purpose;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@Transactional
class FirstAdminTest {

    private static final String PASSWORD = "senha do administrador";

    @Autowired
    private UserRepository users;

    @Autowired
    private VerificationTokens tokens;

    @Autowired
    private Passwords passwords;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void semAdministrador() {
        jdbc.sql("DELETE FROM user_roles WHERE role = 'ADMIN'").update();
    }

    @Test
    void criaAContaJaConfirmadaEUmaVezSo() {
        String email = AccountFlow.newEmail();
        run(email, PASSWORD);

        User admin = users.findByEmail(email).orElseThrow();
        assertThat(admin.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(passwords.matches(PASSWORD, admin.passwordHash())).isTrue();
        assertThat(users.rolesOf(admin.id())).isEqualTo(List.of(Role.STUDENT, Role.ADMIN));

        String other = AccountFlow.newEmail();
        run(other, PASSWORD);
        assertThat(users.findByEmail(other)).isEmpty();
    }

    @Test
    void contaConfirmadaMantemASenhaDoDono() {
        String email = AccountFlow.newEmail();
        UUID id = users.insertPending("Ana", email, passwords.hash("senha da dona")).orElseThrow();
        users.activate(id);

        run(email, PASSWORD);

        assertThat(users.rolesOf(id)).contains(Role.ADMIN);
        assertThat(passwords.matches("senha da dona", users.findById(id).orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void contaPendenteTrocaASenhaDesconhecidaEPerdeOLink() {
        String email = AccountFlow.newEmail();
        UUID id = users.insertPending("Estranho", email, passwords.hash("senha de um estranho")).orElseThrow();
        String token = tokens.issue(id, Purpose.EMAIL_VERIFICATION);

        run(email, PASSWORD);

        assertThat(passwords.matches(PASSWORD, users.findById(id).orElseThrow().passwordHash())).isTrue();
        assertThat(tokens.consume(token, Purpose.EMAIL_VERIFICATION)).isEmpty();
    }

    @Test
    void semVariavelNaoCriaNadaESenhaCurtaImpedeSubir() {
        run("", "");
        assertThat(users.hasAnyAdmin()).isFalse();

        assertThatThrownBy(() -> run(AccountFlow.newEmail(), "curta")).hasMessageContaining("ADMIN_PASSWORD");
    }

    private void run(String email, String password) {
        var properties = new IdentityProperties("", "", null, new IdentityProperties.Admin(email, password), null);
        new FirstAdmin(users, tokens, passwords, jdbc, properties).run(null);
    }
}
