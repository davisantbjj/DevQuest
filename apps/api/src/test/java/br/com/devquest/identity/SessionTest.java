package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@IntegrationTest
@Import({AccountFlow.class, SessionTest.PanelController.class})
class SessionTest {

    private static final String WRONG = "senha errada mesmo";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow flow;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void entraConsultaESai() throws Exception {
        String email = flow.registerActive();
        Cookie session = flow.login(email, AccountFlow.PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles[0]").value("STUDENT"))
                .andExpect(jsonPath("$.hasPassword").value(true))
                .andExpect(jsonPath("$.pendingConsents").isEmpty())
                .andReturn().getResponse().getCookie("SESSION");

        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Souza"));

        flow.post("/api/v1/auth/logout", Map.of(), session).andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("SESSION", 0));
        mvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void oLoginTrocaASessaoEOTokenCsrf() throws Exception {
        String email = flow.registerActive();
        Cookie first = flow.session(email);

        Cookie second = flow.login(email, AccountFlow.PASSWORD, first)
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn().getResponse().getCookie("SESSION");

        assertThat(second.getValue()).isNotEqualTo(first.getValue());
        mvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").cookie(second)).andExpect(status().isOk());
    }

    @Test
    void senhaErradaRespondeIgualParaQuemTemENaoTemConta() throws Exception {
        String known = flow.login(flow.registerActive(), WRONG)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();
        String unknown = flow.login(AccountFlow.newEmail(), WRONG)
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(known).isEqualTo(unknown);
    }

    @Test
    void contaPendenteOuBloqueadaSoApareceComASenhaCerta() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        flow.login(email, WRONG).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));

        jdbc.sql("UPDATE users SET status = 'BLOCKED' WHERE email = ?").param(email).update();
        flow.login(email, WRONG).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        flow.login(email, AccountFlow.PASSWORD).andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));
    }

    @Test
    void aposCincoErrosAEsperaValeAteParaASenhaCertaMasNaoEmOutraRede() throws Exception {
        String email = flow.registerActive();
        for (int i = 0; i < 5; i++) {
            flow.loginFrom("10.0.0.1", email, WRONG).andExpect(status().isUnauthorized());
        }
        String wait = flow.loginFrom("10.0.0.1", email, AccountFlow.PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(header().exists("Retry-After"))
                .andReturn().getResponse().getHeader("Retry-After");
        assertThat(Integer.parseInt(wait)).isBetween(20, 30);

        flow.loginFrom("10.0.0.2", email, AccountFlow.PASSWORD).andExpect(status().isOk());
    }

    @Test
    void passadaAEsperaOProximoErroDobraOTempo() throws Exception {
        String email = flow.registerActive();
        for (int i = 0; i < 5; i++) {
            flow.loginFrom("10.0.0.3", email, WRONG);
        }
        jdbc.sql("UPDATE attempt_limits SET blocked_until = now() WHERE blocked_until IS NOT NULL").update();

        flow.loginFrom("10.0.0.3", email, WRONG).andExpect(status().isUnauthorized());
        String wait = flow.loginFrom("10.0.0.3", email, WRONG)
                .andExpect(status().isTooManyRequests()).andReturn().getResponse().getHeader("Retry-After");
        assertThat(Integer.parseInt(wait)).isBetween(50, 60);
    }

    @Test
    void semTokenCsrfNadaMuda() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void oCookieCsrfPodeSerLidoPelaTelaENaoAbreSessao() throws Exception {
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isNoContent())
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
                .andExpect(cookie().doesNotExist("SESSION"));
    }

    @Test
    void alunoNaoEntraNoPainelEEditorSoFazOQueOPapelPermite() throws Exception {
        mvc.perform(get("/api/v1/admin/sample")).andExpect(status().isUnauthorized());

        String email = flow.registerActive();
        mvc.perform(get("/api/v1/admin/sample").cookie(flow.session(email))).andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        grant(email, "CONTENT_EDITOR");
        Cookie editor = flow.session(email);
        mvc.perform(get("/api/v1/admin/sample").cookie(editor)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/sample/admin-only").cookie(editor)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        grant(email, "ADMIN");
        mvc.perform(get("/api/v1/admin/sample/admin-only").cookie(flow.session(email))).andExpect(status().isOk());
    }

    private void grant(String email, String role) {
        UUID id = jdbc.sql("SELECT id FROM users WHERE email = ?").param(email).query(UUID.class).single();
        jdbc.sql("INSERT INTO user_roles VALUES (?, ?)").params(id, role).update();
    }

    /** O painel só ganha endereços na parte 3; estes existem para testar as regras de papel. */
    @RestController
    static class PanelController {

        @GetMapping("/api/v1/admin/sample")
        void sample() {
        }

        @GetMapping("/api/v1/admin/sample/admin-only")
        @PreAuthorize("hasRole('ADMIN')")
        public void adminOnly() {
        }
    }
}
