package br.com.devquest.administration;

import br.com.devquest.content.ContentChanged;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Registra quem mudou o quê. Usa a transação da própria mudança e falha se não houver uma. */
@Component
class AuditLog {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLog(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(ContentChanged change) {
        jdbc.sql("""
                        INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, metadata)
                        VALUES (:actor, :action, :type, :target, CAST(:metadata AS jsonb))""")
                .param("actor", change.actorId())
                .param("action", change.action())
                .param("type", change.targetType())
                .param("target", change.targetId())
                .param("metadata", json.writeValueAsString(change.metadata()))
                .update();
    }
}
