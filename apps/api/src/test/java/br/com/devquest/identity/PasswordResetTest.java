package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.MailInbox;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import(AccountFlow.class)
class PasswordResetTest {

    private static final String NEW_PASSWORD = "outra senha comprida";

    @Autowired
    private AccountFlow flow;

    @Autowired
    private MailInbox inbox;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void trocarASenhaDerrubaTodasAsSessoesEAvisaODono() throws Exception {
        String email = flow.registerActive();
        Cookie phone = flow.session(email);
        Cookie laptop = flow.session(email);
        Cookie someoneElse = flow.session(flow.registerActive());

        String token = request(email, 2);
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        flow.me(phone).andExpect(status().isUnauthorized());
        flow.me(laptop).andExpect(status().isUnauthorized());
        flow.me(someoneElse).andExpect(status().isOk());
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isUnauthorized());
        flow.login(email, NEW_PASSWORD).andExpect(status().isOk());
        assertThat(inbox.to(email, 3).getLast().getSubject()).contains("mudou");
    }

    @Test
    void oLinkValeTrintaMinutosEUmaVezSo() throws Exception {
        String email = flow.registerActive();
        String first = request(email, 2);
        String second = request(email, 3);
        long minutes = jdbc.sql("""
                        SELECT round(extract(epoch FROM expires_at - now()) / 60) FROM user_tokens
                        WHERE purpose = 'PASSWORD_RESET' AND user_id = (SELECT id FROM users WHERE email = ?) LIMIT 1""")
                .param(email).query(Long.class).single();
        assertThat(minutes).isEqualTo(30);

        reset(second, NEW_PASSWORD).andExpect(status().isNoContent());
        reset(second, NEW_PASSWORD).andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        // Os outros links pedidos antes também deixam de valer.
        reset(first, NEW_PASSWORD).andExpect(status().isGone());
    }

    @Test
    void linkVencidoNaoTrocaASenha() throws Exception {
        String email = flow.registerActive();
        String token = request(email, 2);
        jdbc.sql("""
                UPDATE user_tokens SET expires_at = now() - interval '1 second'
                WHERE purpose = 'PASSWORD_RESET' AND user_id = (SELECT id FROM users WHERE email = ?)""")
                .param(email).update();

        reset(token, NEW_PASSWORD).andExpect(status().isGone());
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isOk());
    }

    @Test
    void umTipoDeLinkNaoServeNoLugarDoOutro() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String confirmation = MailInbox.tokenIn(inbox.to(email, 1).getFirst());
        reset(confirmation, NEW_PASSWORD).andExpect(status().isGone());

        flow.verify(request(email, 2)).andExpect(status().isGone());
    }

    @Test
    void contaPendenteFicaConfirmadaPorqueOLinkProvouOEmail() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String confirmation = MailInbox.tokenIn(inbox.to(email, 1).getFirst());

        reset(request(email, 2), NEW_PASSWORD).andExpect(status().isNoContent());

        flow.login(email, NEW_PASSWORD).andExpect(status().isOk());
        flow.verify(confirmation).andExpect(status().isGone());
    }

    @Test
    void contaBloqueadaNaoRecebeLinkNemUsaUmAntigo() throws Exception {
        String email = flow.registerActive();
        String token = request(email, 2);
        jdbc.sql("UPDATE users SET status = 'BLOCKED' WHERE email = ?").param(email).update();

        reset(token, NEW_PASSWORD).andExpect(status().isGone());
        flow.post("/api/v1/auth/password-reset-requests", Map.of("email", email)).andExpect(status().isAccepted());
        inbox.to(email, 2);
    }

    @Test
    void quemNaoTemContaRecebeAMesmaRespostaEOMesmoLimite() throws Exception {
        String unknown = AccountFlow.newEmail();
        for (int i = 0; i < 5; i++) {
            flow.post("/api/v1/auth/password-reset-requests", Map.of("email", unknown)).andExpect(status().isAccepted());
        }
        flow.post("/api/v1/auth/password-reset-requests", Map.of("email", unknown))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        inbox.to(unknown, 0);
    }

    @Test
    void quemErrouASenhaENaoLembrouEntraSemEsperarDepoisDeTrocar() throws Exception {
        String email = flow.registerActive();
        for (int i = 0; i < 5; i++) {
            flow.login(email, "senha errada mesmo");
        }
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isTooManyRequests());

        reset(request(email, 2), NEW_PASSWORD).andExpect(status().isNoContent());
        flow.login(email, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void senhaCurtaNaoGastaOLink() throws Exception {
        String email = flow.registerActive();
        String token = request(email, 2);
        reset(token, "curta").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    private String request(String email, int expectedMessages) throws Exception {
        flow.post("/api/v1/auth/password-reset-requests", Map.of("email", email)).andExpect(status().isAccepted());
        return MailInbox.tokenIn(inbox.to(email, expectedMessages).getLast());
    }

    private ResultActions reset(String token, String password) throws Exception {
        return flow.post("/api/v1/auth/password-resets", Map.of("token", token, "newPassword", password));
    }
}
