package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@Import(AccountFlow.class)
class ProfileTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow flow;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void aPrimeiraConfiguracaoFicaGuardadaEPodeMudar() throws Exception {
        Cookie session = flow.session(flow.registerActive());
        flow.me(session).andExpect(jsonPath("$.profile").isEmpty()).andExpect(jsonPath("$.googleLinked").value(false));

        flow.send(HttpMethod.PUT, "/api/v1/me/profile", profile(), session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startingPoint").value("LEVEL_ASSESSMENT"));
        flow.me(session)
                .andExpect(jsonPath("$.profile.universityCourse").value("Sistemas de Informação"))
                .andExpect(jsonPath("$.profile.goals[1]").value("primeiro-emprego"))
                .andExpect(jsonPath("$.profile.priorKnowledge[0]").value("git"))
                .andExpect(jsonPath("$.profile.timezone").value("America/Manaus"));

        Map<String, Object> changed = profile();
        changed.put("universityCourse", " ");
        changed.put("goals", List.of());
        changed.put("dailyGoalMinutes", 45);
        flow.send(HttpMethod.PUT, "/api/v1/me/profile", changed, session).andExpect(status().isOk());
        flow.me(session)
                .andExpect(jsonPath("$.profile.universityCourse").isEmpty())
                .andExpect(jsonPath("$.profile.goals").isEmpty())
                .andExpect(jsonPath("$.profile.dailyGoalMinutes").value(45));
    }

    @ParameterizedTest
    @CsvSource({
        "timezone, Marte/Olimpo",
        "timezone,",
        "dailyGoalMinutes, 4",
        "dailyGoalMinutes, 241",
        "startingPoint,",
        "experienceLevel,",
    })
    void campoInvalidoDizQualFoi(String field, String value) throws Exception {
        Cookie session = flow.session(flow.registerActive());
        Map<String, Object> body = profile();
        body.put(field, value);

        flow.send(HttpMethod.PUT, "/api/v1/me/profile", body, session)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
        flow.me(session).andExpect(jsonPath("$.profile").isEmpty());
    }

    @Test
    void trocaONome() throws Exception {
        Cookie session = flow.session(flow.registerActive());
        flow.send(HttpMethod.PATCH, "/api/v1/me", Map.of("name", "  Bia Lima "), session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bia Lima"));
        flow.send(HttpMethod.PATCH, "/api/v1/me", Map.of("name", "B"), session)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void sairDeTodosOsAparelhosEncerraAsSessoesSoDessaPessoa() throws Exception {
        String email = flow.registerActive();
        Cookie phone = flow.session(email);
        Cookie laptop = flow.session(email);
        Cookie someoneElse = flow.session(flow.registerActive());

        flow.post("/api/v1/auth/logout-all", Map.of(), laptop).andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("SESSION", 0));

        flow.me(phone).andExpect(status().isUnauthorized());
        flow.me(laptop).andExpect(status().isUnauthorized());
        flow.me(someoneElse).andExpect(status().isOk());
    }

    @Test
    void pedeOAceiteDaVersaoNovaEGuardaVersaoEData() throws Exception {
        String email = flow.registerActive();
        Cookie session = flow.session(email);
        jdbc.sql("""
                UPDATE user_consents SET version = '0.0'
                WHERE document = 'TERMS' AND user_id = (SELECT id FROM users WHERE email = ?)""").param(email).update();
        flow.me(session).andExpect(jsonPath("$.pendingConsents.length()").value(1))
                .andExpect(jsonPath("$.pendingConsents[0].document").value("TERMS"));

        flow.post("/api/v1/me/consents", consents("0.0"), session)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CONSENT_OUTDATED"));
        flow.post("/api/v1/me/consents", consents("0.1"), session).andExpect(status().isNoContent());
        flow.post("/api/v1/me/consents", consents("0.1"), session).andExpect(status().isNoContent());

        flow.me(session).andExpect(jsonPath("$.pendingConsents").isEmpty());
        assertThat(jdbc.sql("""
                        SELECT version FROM user_consents WHERE document = 'TERMS' AND accepted_at IS NOT NULL
                          AND user_id = (SELECT id FROM users WHERE email = ?) ORDER BY version""")
                .param(email).query(String.class).list()).containsExactly("0.0", "0.1");
    }

    @Test
    void semCredencialOBotaoDoGoogleNaoApareceEOEnderecoExplica() throws Exception {
        mvc.perform(get("/api/v1/auth/providers")).andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(false));
        mvc.perform(get("/api/v1/auth/google")).andExpect(status().isFound())
                .andExpect(header().string("Location", "http://localhost:5173/entrar?erro=google-indisponivel"));
    }

    private static Map<String, Object> consents(String termsVersion) {
        return Map.of("consents", List.of(Map.of("document", "TERMS", "version", termsVersion),
                Map.of("document", "PRIVACY", "version", "0.4")));
    }

    private static Map<String, Object> profile() {
        return new HashMap<>(Map.of(
                "universityCourse", " Sistemas de Informação ",
                "startingPoint", "LEVEL_ASSESSMENT",
                "experienceLevel", "BASIC",
                "goals", List.of("faculdade", "primeiro-emprego"),
                "priorKnowledge", List.of("git"),
                "timezone", "America/Manaus",
                "dailyGoalMinutes", 20));
    }
}
