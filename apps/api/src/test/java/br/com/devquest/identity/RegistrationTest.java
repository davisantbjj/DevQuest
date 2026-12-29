package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.MailInbox;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
@Import(AccountFlow.class)
class RegistrationTest {

    @Autowired
    private AccountFlow flow;

    @Autowired
    private MailInbox inbox;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void cadastroGuardaSenhaETokenSoComoHashERegistraOAceite() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register("  " + email.toUpperCase() + " ").andExpect(status().isAccepted()).andExpect(content().string(""));

        String token = MailInbox.tokenIn(inbox.to(email, 1).getFirst());
        Map<String, Object> user = jdbc.sql("SELECT * FROM users WHERE email = ?").param(email).query().singleRow();
        assertThat(user.get("status")).isEqualTo("PENDING_VERIFICATION");
        assertThat(user.get("password_hash").toString()).startsWith("$argon2id$").doesNotContain(AccountFlow.PASSWORD);
        assertThat(jdbc.sql("SELECT token_hash FROM user_tokens WHERE user_id = ?").param(user.get("id"))
                .query(String.class).single()).hasSize(64).isNotEqualTo(token);
        assertThat(jdbc.sql("SELECT role FROM user_roles WHERE user_id = ?").param(user.get("id"))
                .query(String.class).list()).containsExactly("STUDENT");
        assertThat(jdbc.sql("SELECT document FROM user_consents WHERE user_id = ?").param(user.get("id"))
                .query(String.class).list()).containsExactlyInAnyOrder("TERMS", "PRIVACY");
    }

    @Test
    void emailRepetidoRecebeAMesmaRespostaEAvisaODono() throws Exception {
        String email = flow.registerActive();

        flow.register(email).andExpect(status().isAccepted()).andExpect(content().string(""));

        assertThat(inbox.to(email, 2).getLast().getText()).contains("já existe").doesNotContain("confirmar-email");
        assertThat(count(email)).isEqualTo(1);
    }

    @Test
    void repetirOCadastroPendenteNaoTrocaASenhaDoPrimeiro() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        inbox.to(email, 1);

        Map<String, Object> second = new HashMap<>(AccountFlow.registration(email));
        second.put("password", "senha de outra pessoa");
        flow.post("/api/v1/auth/register", second).andExpect(status().isAccepted());
        flow.verify(MailInbox.tokenIn(inbox.to(email, 2).getLast())).andExpect(status().isNoContent());

        flow.login(email, "senha de outra pessoa").andExpect(status().isUnauthorized());
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isOk());
    }

    @Test
    void cadastrosSimultaneosCriamUmaContaSo() throws Exception {
        String email = AccountFlow.newEmail();
        Callable<Integer> register = () -> flow.register(email).andReturn().getResponse().getStatus();
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (var result : pool.invokeAll(List.of(register, register, register, register))) {
                assertThat(result.get()).isEqualTo(202);
            }
        }
        assertThat(count(email)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
        "name, ' a '",
        "name, 'Ana\nSouza'",
        "email, sem-arroba",
        "email, ana@localhost",
        "email, 'ana@exemplo.com\nBcc: x@exemplo.com'",
        "password, curta"
    })
    void campoInvalidoDizQualFoi(String field, String value) throws Exception {
        Map<String, Object> body = new HashMap<>(AccountFlow.registration(AccountFlow.newEmail()));
        body.put(field, value);

        flow.post("/api/v1/auth/register", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    void exigeOsDoisAceitesNaVersaoAtual() throws Exception {
        Map<String, Object> body = new HashMap<>(AccountFlow.registration(AccountFlow.newEmail()));
        body.put("consents", List.of(Map.of("document", "TERMS", "version", "0.1")));
        flow.post("/api/v1/auth/register", body)
                .andExpect(jsonPath("$.errors[0].field").value("consents"));

        body.put("consents", List.of(Map.of("document", "TERMS", "version", "0.1"),
                Map.of("document", "PRIVACY", "version", "antiga")));
        flow.post("/api/v1/auth/register", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONSENT_OUTDATED"));
    }

    @Test
    void oLinkFuncionaUmaVezSo() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String token = MailInbox.tokenIn(inbox.to(email, 1).getFirst());

        flow.verify(token).andExpect(status().isNoContent());
        flow.verify(token).andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    @Test
    void oLinkVenceEDaParaPedirOutro() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String expired = MailInbox.tokenIn(inbox.to(email, 1).getFirst());
        jdbc.sql("""
                UPDATE user_tokens SET expires_at = expires_at - interval '24 hours'
                WHERE user_id = (SELECT id FROM users WHERE email = ?)""").param(email).update();

        flow.verify(expired).andExpect(status().isGone());

        flow.post("/api/v1/auth/verification-emails", Map.of("email", email)).andExpect(status().isAccepted());
        flow.verify(MailInbox.tokenIn(inbox.to(email, 2).getLast())).andExpect(status().isNoContent());
    }

    @Test
    void contaBloqueadaNaoVoltaPorUmLinkAntigo() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String token = MailInbox.tokenIn(inbox.to(email, 1).getFirst());
        jdbc.sql("UPDATE users SET status = 'BLOCKED' WHERE email = ?").param(email).update();

        flow.verify(token).andExpect(status().isGone());
    }

    @Test
    void reenvioNaoRevelaQuemTemContaETemLimite() throws Exception {
        String unknown = AccountFlow.newEmail();
        for (int i = 0; i < 5; i++) {
            flow.post("/api/v1/auth/verification-emails", Map.of("email", unknown)).andExpect(status().isAccepted());
        }
        flow.post("/api/v1/auth/verification-emails", Map.of("email", unknown))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        inbox.to(unknown, 0);
    }

    private int count(String email) {
        return jdbc.sql("SELECT count(*) FROM users WHERE email = ?").param(email).query(Integer.class).single();
    }
}
