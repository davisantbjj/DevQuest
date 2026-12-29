package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.devquest.MailInbox;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;

/** Faz pelos endpoints o que a tela faz. Cada chamada pode vir de um IP diferente. */
@Component
class AccountFlow {

    static final String PASSWORD = "uma senha comprida";
    static final String CSRF = "token-de-teste";

    private final MockMvc mvc;
    private final MailInbox inbox;
    private final JsonMapper json = JsonMapper.shared();

    AccountFlow(MockMvc mvc, MailInbox inbox) {
        this.mvc = mvc;
        this.inbox = inbox;
    }

    static String newEmail() {
        return "aluno-" + UUID.randomUUID() + "@exemplo.com";
    }

    ResultActions register(String email) throws Exception {
        return post("/api/v1/auth/register", registration(email));
    }

    static Map<String, Object> registration(String email) {
        return Map.of("name", "Ana Souza", "email", email, "password", PASSWORD, "consents", java.util.List.of(
                Map.of("document", "TERMS", "version", "0.1"), Map.of("document", "PRIVACY", "version", "0.2")));
    }

    String registerActive() throws Exception {
        String email = newEmail();
        register(email);
        String token = MailInbox.tokenIn(inbox.to(email, 1).getFirst());
        assertThat(verify(token).andReturn().getResponse().getStatus()).isEqualTo(204);
        return email;
    }

    ResultActions verify(String token) throws Exception {
        return post("/api/v1/auth/verify-email", Map.of("token", token));
    }

    ResultActions login(String email, String password, Cookie... cookies) throws Exception {
        return loginFrom("127.0.0.1", email, password, cookies);
    }

    ResultActions loginFrom(String ip, String email, String password, Cookie... cookies) throws Exception {
        return mvc.perform(json(HttpMethod.POST, "/api/v1/auth/login", Map.of("email", email, "password", password), cookies)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }));
    }

    Cookie session(String email) throws Exception {
        MockHttpServletResponse response = login(email, PASSWORD).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getCookie("SESSION");
    }

    ResultActions post(String path, Object body, Cookie... cookies) throws Exception {
        return send(HttpMethod.POST, path, body, cookies);
    }

    ResultActions send(HttpMethod method, String path, Object body, Cookie... cookies) throws Exception {
        return mvc.perform(json(method, path, body, cookies));
    }

    ResultActions me(Cookie session) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/api/v1/me").cookie(session));
    }

    private MockHttpServletRequestBuilder json(HttpMethod method, String path, Object body, Cookie... cookies) {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path)
                .cookie(new Cookie("XSRF-TOKEN", CSRF))
                .header("X-XSRF-TOKEN", CSRF)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        return cookies.length == 0 ? request : request.cookie(cookies);
    }
}
