package br.com.devquest.identity;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lê as linhas de uma pessoa já como JSON. Cada coluna vira um campo com o nome dado na consulta. */
@Component
public class PersonalRows {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    PersonalRows(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** @param sql consulta que usa {@code :user} */
    public JsonNode list(String sql, UUID user) {
        return json.readTree(jdbc.sql("SELECT coalesce(json_agg(r), '[]')::text FROM (" + sql + ") r")
                .param("user", user).query(String.class).single());
    }

    /** Para o que existe uma vez só. Nulo se não houver. */
    public JsonNode one(String sql, UUID user) {
        JsonNode rows = list(sql, user);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
