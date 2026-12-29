package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.MailInbox;
import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@Import(AccountFlow.class)
class GoogleLoginTest {

    private static final String HOME = "http://localhost:5173/inicio";
    private static final String CALLBACK = "/api/v1/auth/google/callback";

    private static FakeGoogle google;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow flow;

    @Autowired
    private MailInbox inbox;

    @Autowired
    private JdbcClient jdbc;

    /** O começo do login: o que foi pedido ao Google e o cookie do navegador que pediu. */
    private record Started(Map<String, String> request, Cookie cookie) {
    }

    @DynamicPropertySource
    static void useFakeGoogle(DynamicPropertyRegistry registry) throws Exception {
        google = new FakeGoogle();
        registry.add("devquest.google.client-id", () -> FakeGoogle.CLIENT_ID);
        registry.add("devquest.google.client-secret", () -> FakeGoogle.CLIENT_SECRET);
        registry.add("devquest.google.token-uri", () -> google.url() + "/token");
        registry.add("devquest.google.jwk-set-uri", () -> google.url() + "/certs");
        registry.add("devquest.google.issuer", () -> google.url());
    }

    @AfterAll
    static void stop() {
        google.close();
    }

    @Test
    void oPedidoAoGoogleLevaStateNonceEPkce() throws Exception {
        Started started = start();
        assertThat(started.request()).containsEntry("client_id", FakeGoogle.CLIENT_ID)
                .containsEntry("redirect_uri", "http://localhost:5173" + CALLBACK)
                .containsEntry("code_challenge_method", "S256")
                .containsEntry("scope", "openid email profile")
                .containsKeys("state", "nonce", "code_challenge");
        mvc.perform(get("/api/v1/auth/providers")).andExpect(jsonPath("$.google").value(true));
        // Quem desiste no meio não deixa uma sessão de 30 dias no banco.
        assertThat(jdbc.sql("SELECT max_inactive_interval FROM spring_session WHERE principal_name IS NULL")
                .query(Integer.class).list()).isNotEmpty().allMatch(seconds -> seconds == 600);
    }

    @Test
    void emailNovoCriaContaAtivaSemSenhaEComTermosAAceitar() throws Exception {
        String email = AccountFlow.newEmail();
        Started started = start();
        MockHttpServletResponse response = finish(started, UUID.randomUUID().toString(), email.toUpperCase());

        assertThat(response.getRedirectedUrl()).isEqualTo(HOME);
        Cookie session = response.getCookie("SESSION");
        assertThat(session.getValue()).isNotEqualTo(started.cookie().getValue());
        // O código que o navegador tinha antes do login não pode abrir a conta (fixação de sessão).
        flow.me(started.cookie()).andExpect(status().isUnauthorized());
        flow.me(session).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.name").value("Ana do Google"))
                .andExpect(jsonPath("$.roles[0]").value("STUDENT"))
                .andExpect(jsonPath("$.hasPassword").value(false))
                .andExpect(jsonPath("$.googleLinked").value(true))
                .andExpect(jsonPath("$.pendingConsents.length()").value(2));
        inbox.to(email, 0);
    }

    @Test
    void quemVoltaEntraNaMesmaContaMesmoSeOEmailDoGoogleMudou() throws Exception {
        String subject = UUID.randomUUID().toString();
        String email = AccountFlow.newEmail();
        String first = id(finish(start(), subject, email));

        String second = id(finish(start(), subject, AccountFlow.newEmail()));

        assertThat(second).isEqualTo(first);
    }

    @Test
    void contaConfirmadaComOMesmoEmailELigadaEMantemASenha() throws Exception {
        String email = flow.registerActive();
        Cookie session = finish(start(), UUID.randomUUID().toString(), email).getCookie("SESSION");

        flow.me(session).andExpect(jsonPath("$.name").value("Ana Souza"))
                .andExpect(jsonPath("$.hasPassword").value(true))
                .andExpect(jsonPath("$.googleLinked").value(true))
                .andExpect(jsonPath("$.pendingConsents").isEmpty());
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isOk());
        assertThat(inbox.to(email, 2).getLast().getSubject()).contains("Google");
    }

    @Test
    void contaNaoConfirmadaPerdeASenhaOAceiteEOsLinksDeQuemCadastrou() throws Exception {
        String email = AccountFlow.newEmail();
        flow.register(email);
        String confirmation = MailInbox.tokenIn(inbox.to(email, 1).getFirst());

        Cookie session = finish(start(), UUID.randomUUID().toString(), email).getCookie("SESSION");

        flow.me(session).andExpect(jsonPath("$.name").value("Ana do Google"))
                .andExpect(jsonPath("$.hasPassword").value(false))
                .andExpect(jsonPath("$.pendingConsents.length()").value(2));
        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isUnauthorized());
        flow.verify(confirmation).andExpect(status().isGone());
    }

    @Test
    void quemSoUsaOGooglePodeCriarUmaSenha() throws Exception {
        String email = AccountFlow.newEmail();
        finish(start(), UUID.randomUUID().toString(), email);

        flow.post("/api/v1/auth/password-reset-requests", Map.of("email", email));
        flow.post("/api/v1/auth/password-resets", Map.of(
                "token", MailInbox.tokenIn(inbox.to(email, 1).getFirst()), "newPassword", AccountFlow.PASSWORD))
                .andExpect(status().isNoContent());

        flow.login(email, AccountFlow.PASSWORD).andExpect(status().isOk());
    }

    @Test
    void emailQueOGoogleNaoConfirmouNaoEntra() throws Exception {
        String email = flow.registerActive();
        assertRefused(finish(start(), claims -> claims.claim("email", email).claim("email_verified", false)),
                "google-email");
    }

    @Test
    void contaBloqueadaNaoEntraNemJaLigadaNemPeloEmail() throws Exception {
        String subject = UUID.randomUUID().toString();
        String email = AccountFlow.newEmail();
        finish(start(), subject, email);
        jdbc.sql("UPDATE users SET status = 'BLOCKED' WHERE email = ?").param(email).update();

        assertRefused(finish(start(), subject, email), "google-bloqueada");
        assertRefused(finish(start(), UUID.randomUUID().toString(), email), "google-bloqueada");
    }

    @Test
    void outroGoogleComOMesmoEmailNaoTomaAConta() throws Exception {
        String email = AccountFlow.newEmail();
        finish(start(), UUID.randomUUID().toString(), email);

        assertRefused(finish(start(), UUID.randomUUID().toString(), email), "google-outra-conta");
    }

    @Test
    void recusaTokenComQualquerCampoErrado() throws Exception {
        List<UnaryOperator<JWTClaimsSet.Builder>> wrong = List.of(
                claims -> claims.issuer("https://outro.exemplo"),
                claims -> claims.audience("outro-cliente"),
                claims -> claims.claim("nonce", "outro"),
                claims -> claims.issueTime(Date.from(Instant.now().minusSeconds(7200)))
                        .expirationTime(Date.from(Instant.now().minusSeconds(3600))));
        for (var change : wrong) {
            assertRefused(finish(start(), change), "google-falhou");
        }

        Started started = start();
        JWTClaimsSet claims = google.claims(started.request().get("nonce"), "s", AccountFlow.newEmail()).build();
        String forged = google.authorize(started.request(), claims, FakeGoogle.newKey());
        assertRefused(callback(started, forged, started.request().get("state")), "google-falhou");
    }

    @Test
    void recusaRetornoQueNaoComecouNesteNavegador() throws Exception {
        Started attacker = start();
        String code = google.authorize(attacker.request(),
                google.claims(attacker.request().get("nonce"), "s", AccountFlow.newEmail()).build());
        String state = attacker.request().get("state");

        assertRefused(callback(start(), code, state), "google-falhou");
        assertRefused(callback(attacker, code, "outro-state"), "google-falhou");
        assertRefused(mvc.perform(get(CALLBACK).param("code", code).param("state", state)).andReturn().getResponse(),
                "google-falhou");
        assertRefused(mvc.perform(get(CALLBACK)).andReturn().getResponse(), "google-falhou");
    }

    @Test
    void desistirNoGoogleVoltaParaOLogin() throws Exception {
        Started started = start();
        assertRefused(mvc.perform(get(CALLBACK).param("error", "access_denied")
                .param("state", started.request().get("state")).cookie(started.cookie())).andReturn().getResponse(),
                "google-cancelado");
    }

    private Started start() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/v1/auth/google")).andExpect(status().isFound())
                .andReturn().getResponse();
        String location = response.getRedirectedUrl();
        assertThat(location).startsWith("https://accounts.google.com/");
        return new Started(FakeGoogle.parse(URI.create(location).getRawQuery()), response.getCookie("SESSION"));
    }

    private MockHttpServletResponse finish(Started started, String subject, String email) throws Exception {
        return finish(started, claims -> claims.subject(subject).claim("email", email));
    }

    private MockHttpServletResponse finish(Started started, UnaryOperator<JWTClaimsSet.Builder> change)
            throws Exception {
        var claims = google.claims(started.request().get("nonce"), UUID.randomUUID().toString(),
                AccountFlow.newEmail());
        String code = google.authorize(started.request(), change.apply(claims).build());
        return callback(started, code, started.request().get("state"));
    }

    private MockHttpServletResponse callback(Started started, String code, String state) throws Exception {
        return mvc.perform(get(CALLBACK).param("code", code).param("state", state).cookie(started.cookie()))
                .andReturn().getResponse();
    }

    private String id(MockHttpServletResponse response) throws Exception {
        return tools.jackson.databind.json.JsonMapper.shared().readTree(
                flow.me(response.getCookie("SESSION")).andReturn().getResponse().getContentAsString())
                .get("id").asString();
    }

    private void assertRefused(MockHttpServletResponse response, String reason) throws Exception {
        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/entrar?erro=" + reason);
        Cookie session = response.getCookie("SESSION");
        if (session != null && session.getMaxAge() != 0) {
            flow.me(session).andExpect(status().isUnauthorized());
        }
    }
}
