package br.com.devquest.administration;

import br.com.devquest.content.Catalog.PageInfo;
import br.com.devquest.content.ContentChanged;
import br.com.devquest.identity.AccountChanged;
import br.com.devquest.identity.PersonalData;
import br.com.devquest.identity.PersonalRows;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Registra e mostra quem mudou o quê. Grava na transação da própria mudança e falha se não houver uma. */
@Component
class AuditLog implements PersonalData {

    private static final String USER = "USER";

    private static final String MATCHING = """
             FROM audit_logs l
            WHERE (CAST(:actor AS uuid) IS NULL OR l.actor_user_id = CAST(:actor AS uuid))
              AND (CAST(:type AS text) IS NULL OR l.target_type = CAST(:type AS text))
              AND (CAST(:target AS uuid) IS NULL OR l.target_id = CAST(:target AS uuid))
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final PersonalRows rows;

    AuditLog(JdbcClient jdbc, JsonMapper json, PersonalRows rows) {
        this.jdbc = jdbc;
        this.json = json;
        this.rows = rows;
    }

    /** @param targetName o título que o conteúdo tinha, ou o nome atual da pessoa */
    record Entry(UUID id, UUID actorId, String actorName, String action, String targetType, UUID targetId,
            String targetName, JsonNode metadata, Instant createdAt) {
    }

    record AuditPage(List<Entry> items, PageInfo page) {
    }

    /** Cada filtro nulo não filtra. */
    record Filter(UUID actorId, String targetType, UUID targetId) {
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(ContentChanged change) {
        write(change.actorId(), change.action(), change.targetType(), change.targetId(), change.metadata());
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(AccountChanged change) {
        write(change.actorId(), change.action(), USER, change.userId(), change.metadata());
    }

    private void write(UUID actor, String action, String type, UUID target, Map<String, Object> metadata) {
        jdbc.sql("""
                        INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, metadata)
                        VALUES (:actor, :action, :type, :target, CAST(:metadata AS jsonb))""")
                .param("actor", actor)
                .param("action", action)
                .param("type", type)
                .param("target", target)
                .param("metadata", json.writeValueAsString(metadata))
                .update();
    }

    /** Do mais novo para o mais antigo. */
    @Transactional(readOnly = true)
    public AuditPage find(Filter filter, int page, int size) {
        long total = matching("SELECT count(*)" + MATCHING, filter).query(Long.class).single();
        // Os nomes entram só nas linhas da página.
        List<Entry> items = matching("""
                        SELECT e.*, a.name AS actor_name,
                          CASE e.target_type WHEN 'USER' THEN t.name ELSE e.metadata ->> 'title' END AS target_name
                        FROM (SELECT l.*""" + MATCHING + """
                              ORDER BY l.created_at DESC, l.id LIMIT :size OFFSET :offset) e
                          LEFT JOIN users a ON a.id = e.actor_user_id
                          LEFT JOIN users t ON e.target_type = 'USER' AND t.id = e.target_id
                        ORDER BY e.created_at DESC, e.id""", filter)
                .param("size", size)
                .param("offset", (long) page * size)
                .query((row, number) -> new Entry(row.getObject("id", UUID.class),
                        row.getObject("actor_user_id", UUID.class), row.getString("actor_name"),
                        row.getString("action"), row.getString("target_type"), row.getObject("target_id", UUID.class),
                        row.getString("target_name"), json.readTree(row.getString("metadata")),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
        return new AuditPage(items, new PageInfo(page, size, total, (total + size - 1) / size));
    }

    private JdbcClient.StatementSpec matching(String sql, Filter filter) {
        return jdbc.sql(sql)
                .param("actor", filter.actorId())
                .param("type", filter.targetType())
                .param("target", filter.targetId());
    }

    /** O que a pessoa fez no painel e o que fizeram na conta dela, sem dizer quem fez. */
    @Override
    public Map<String, Object> export(UUID user) {
        return Map.of("registrosDeAuditoria", rows.list("""
                SELECT action AS "acao", target_type AS "tipo", metadata AS "detalhes", created_at AS "em",
                  actor_user_id IS NOT DISTINCT FROM :user AS "feitaPorVoce"
                FROM audit_logs WHERE actor_user_id = :user OR (target_type = 'USER' AND target_id = :user)
                ORDER BY created_at""", user));
    }

    /** O registro continua, com a conta já sem nome. O motivo de um bloqueio é um texto livre sobre a pessoa. */
    @Override
    public void erase(UUID user) {
        jdbc.sql("""
                        UPDATE audit_logs SET metadata = metadata - 'reason'
                        WHERE target_type = 'USER' AND target_id = :user""")
                .param("user", user)
                .update();
    }
}
