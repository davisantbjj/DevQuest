package br.com.devquest.administration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@Import(AccountFlow.class)
class AdminUserTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private JdbcClient jdbc;

    private Cookie admin;
    private String email;
    private String id;

    @BeforeEach
    void umAdministradorEUmAluno() throws Exception {
        admin = accounts.staffSession("ADMIN");
        email = accounts.registerActive();
        id = idOf(email);
    }

    @Test
    void achaPorNomeSemAcentoOuPorEmailSemMostrarASenha() throws Exception {
        String name = "José " + UUID.randomUUID();
        jdbc.sql("UPDATE users SET name = ? WHERE email = ?").params(name, email).update();

        String found = read("/users?q=" + name.replace("José ", "JOSE%20"), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].email").value(email))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].roles", contains("STUDENT")))
                .andReturn().getResponse().getContentAsString();
        assertThat(found).doesNotContain("assword", "argon2");
        read("/users?q=" + email, admin).andExpect(jsonPath("$.items[0].id").value(id));
        // O curinga do LIKE é só um caractere.
        read("/users?q=%25" + email, admin).andExpect(jsonPath("$.page.totalItems").value(0));
        read("/users?size=1", admin).andExpect(jsonPath("$.items.length()").value(1));
        read("/users/" + UUID.randomUUID(), admin).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTENT_EDITOR", "CONTENT_REVIEWER"})
    void soOAdministradorEntra(String role) throws Exception {
        Cookie staff = accounts.staffSession(role);
        read("/users", staff).andExpect(status().isForbidden());
        read("/users/" + id, staff).andExpect(status().isForbidden());
        read("/audit-logs", staff).andExpect(status().isForbidden());
        roles(id, staff, "ADMIN").andExpect(status().isForbidden());
        block(id, true, "Teste", staff).andExpect(status().isForbidden());
    }

    @Test
    void mudarOPapelValeNaHoraEFicaNaAuditoria() throws Exception {
        Cookie student = accounts.session(email);
        roles(id, admin, "CONTENT_EDITOR").andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("STUDENT", "CONTENT_EDITOR")));

        me(student).andExpect(status().isUnauthorized());
        Cookie editor = accounts.session(email);
        read("/areas", editor).andExpect(status().isOk());

        // Salvar sem mudar nada não derruba ninguém nem gera registro.
        roles(id, admin, "STUDENT", "CONTENT_EDITOR").andExpect(status().isOk());
        read("/areas", editor).andExpect(status().isOk());

        roles(id, admin).andExpect(status().isOk());
        read("/areas", editor).andExpect(status().isUnauthorized());

        read("/audit-logs?targetType=USER&targetId=" + id, admin)
                .andExpect(jsonPath("$.items[*].action", contains("USER_ROLES_CHANGED", "USER_ROLES_CHANGED")))
                .andExpect(jsonPath("$.items[1].metadata.before", contains("STUDENT")))
                .andExpect(jsonPath("$.items[1].metadata.after", contains("STUDENT", "CONTENT_EDITOR")))
                .andExpect(jsonPath("$.items[0].targetName").value("Ana Souza"))
                .andExpect(jsonPath("$.items[0].actorName").value("Ana Souza"));
    }

    @Test
    void bloquearDerrubaAsSessoesEImpedeEntrar() throws Exception {
        Cookie phone = accounts.session(email);
        Cookie laptop = accounts.session(email);
        block(id, true, " ", admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
        me(phone).andExpect(status().isOk());

        block(id, true, "Spam", admin).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BLOCKED"));
        me(phone).andExpect(status().isUnauthorized());
        me(laptop).andExpect(status().isUnauthorized());
        login().andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));

        block(id, false, "", admin).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login().andExpect(status().isOk());
        read("/audit-logs?targetId=" + id, admin)
                .andExpect(jsonPath("$.items[*].action", contains("USER_UNBLOCKED", "USER_BLOCKED")))
                .andExpect(jsonPath("$.items[1].metadata.reason").value("Spam"));
    }

    @Test
    void contaSemEmailConfirmadoNaoGanhaPapelNemEBloqueada() throws Exception {
        jdbc.sql("UPDATE users SET status = 'PENDING_VERIFICATION', email_verified_at = NULL WHERE email = ?")
                .param(email).update();
        roles(id, admin, "ADMIN").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        block(id, true, "Teste", admin).andExpect(status().isUnprocessableContent());
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE target_id = ?::uuid").param(id)
                .query(Integer.class).single()).isZero();
    }

    @Test
    void oUltimoAdministradorNaoPerdeOPapelNemABloqueiaNemExcluiAConta() throws Exception {
        roles(id, admin, "ADMIN").andExpect(status().isOk());
        Cookie last = accounts.session(email);
        List<UUID> others = jdbc.sql("""
                        UPDATE users u SET status = 'BLOCKED' WHERE status = 'ACTIVE' AND id <> ?::uuid
                          AND EXISTS (SELECT FROM user_roles WHERE user_id = u.id AND role = 'ADMIN') RETURNING id""")
                .param(id).query(UUID.class).list();
        try {
            for (ResultActions refused : List.of(
                    roles(id, last, "CONTENT_EDITOR"),
                    block(id, true, "Teste", last),
                    accounts.send(HttpMethod.DELETE, "/api/v1/me",
                            Map.of("confirmation", "EXCLUIR", "password", "uma senha comprida"), last))) {
                refused.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("LAST_ADMIN"));
            }
            me(last).andExpect(status().isOk()).andExpect(jsonPath("$.roles", contains("STUDENT", "ADMIN")));
        } finally {
            jdbc.sql("UPDATE users SET status = 'ACTIVE' WHERE id IN (:ids)").param("ids", others).update();
        }
        // Com outro administrador ativo, pode.
        roles(id, last).andExpect(status().isOk());
        me(last).andExpect(status().isUnauthorized());
    }

    @Test
    void aAuditoriaFiltraPorAutorEPorTipo() throws Exception {
        String actor = JsonPath.read(me(admin).andReturn().getResponse().getContentAsString(), "$.id");
        String slug = "area-" + UUID.randomUUID();
        accounts.send(HttpMethod.POST, "/api/v1/admin/areas", Map.of("slug", slug, "title", "Redes", "status", "DRAFT"),
                admin).andExpect(status().isCreated());
        block(id, true, "Spam", admin).andExpect(status().isOk());

        read("/audit-logs?actorId=" + actor, admin)
                .andExpect(jsonPath("$.items[*].action", contains("USER_BLOCKED", "AREA_CREATED")))
                .andExpect(jsonPath("$.items[1].targetName").value("Redes"))
                .andExpect(jsonPath("$.page.totalItems").value(2));
        read("/audit-logs?targetType=AREA&actorId=" + actor, admin)
                .andExpect(jsonPath("$.items[*].action", contains("AREA_CREATED")));
        read("/audit-logs?size=1&page=1&actorId=" + actor, admin)
                .andExpect(jsonPath("$.items[*].action", contains("AREA_CREATED")));
    }

    private String idOf(String address) {
        return jdbc.sql("SELECT id::text FROM users WHERE email = ?").param(address).query(String.class).single();
    }

    private ResultActions read(String path, Cookie user) throws Exception {
        return mvc.perform(get(URI.create("/api/v1/admin" + path)).cookie(user));
    }

    private ResultActions me(Cookie user) throws Exception {
        return mvc.perform(get("/api/v1/me").cookie(user));
    }

    private ResultActions login() throws Exception {
        return accounts.send(HttpMethod.POST, "/api/v1/auth/login",
                Map.of("email", email, "password", "uma senha comprida"));
    }

    private ResultActions roles(String user, Cookie actor, String... roles) throws Exception {
        return accounts.send(HttpMethod.PUT, "/api/v1/admin/users/" + user + "/roles",
                Map.of("roles", List.of(roles)), actor);
    }

    private ResultActions block(String user, boolean blocked, String reason, Cookie actor) throws Exception {
        return accounts.send(HttpMethod.PUT, "/api/v1/admin/users/" + user + "/block",
                Map.of("blocked", blocked, "reason", reason), actor);
    }
}
