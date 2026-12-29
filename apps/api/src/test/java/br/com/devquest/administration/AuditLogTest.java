package br.com.devquest.administration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.content.ContentChanged;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;

@IntegrationTest
@Import(AccountFlow.class)
class AuditLogTest {

    @Autowired
    private AccountFlow flow;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void cadaMudancaGuardaAutorAcaoAlvoEData() throws Exception {
        Cookie editor = flow.staffSession("CONTENT_EDITOR");
        Map<String, String> area = Map.of("slug", "area-" + UUID.randomUUID(), "title", "Dados", "status", "DRAFT");
        String response = flow.send(HttpMethod.POST, "/api/v1/admin/areas", area, editor)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(response, "$.id"));
        flow.send(HttpMethod.PUT, "/api/v1/admin/areas/" + id, area, editor).andExpect(status().isOk());

        assertThat(actions(id)).containsExactly("AREA_CREATED", "AREA_UPDATED");
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM audit_logs l JOIN user_roles r ON r.user_id = l.actor_user_id
                        WHERE l.target_id = ? AND l.target_type = 'AREA' AND r.role = 'CONTENT_EDITOR'
                          AND l.metadata ->> 'title' = 'Dados' AND l.created_at > now() - interval '1 minute'""")
                .param(id).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void mudancaRecusadaNaoDeixaRegistro() throws Exception {
        Cookie editor = flow.staffSession("CONTENT_EDITOR");
        UUID id = UUID.randomUUID();
        flow.send(HttpMethod.PUT, "/api/v1/admin/areas/" + id,
                Map.of("slug", "area-" + id, "title", "Dados", "status", "DRAFT"), editor)
                .andExpect(status().isNotFound());

        assertThat(actions(id)).isEmpty();
    }

    @Test
    void foraDeUmaTransacaoAMudancaFalhaEmVezDeFicarSemRegistro() {
        assertThatThrownBy(() -> events.publishEvent(
                new ContentChanged(null, "AREA_CREATED", "AREA", UUID.randomUUID(), Map.of())))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private List<String> actions(UUID target) {
        return jdbc.sql("SELECT action FROM audit_logs WHERE target_id = ? ORDER BY created_at").param(target)
                .query(String.class).list();
    }
}
