package br.com.devquest.identity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Cadastro, perfil, papéis e aceites. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class AccountData implements PersonalData {

    static final String DELETED_NAME = "Conta excluída";

    private final JdbcClient jdbc;
    private final PersonalRows rows;

    AccountData(JdbcClient jdbc, PersonalRows rows) {
        this.jdbc = jdbc;
        this.rows = rows;
    }

    @Override
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("conta", rows.one("""
                SELECT name AS "nome", email AS "email", email_verified_at AS "emailConfirmadoEm",
                  password_hash IS NOT NULL AS "temSenha",
                  (SELECT provider_subject FROM user_identities WHERE user_id = u.id) AS "codigoNoGoogle",
                  (SELECT json_agg(role ORDER BY role) FROM user_roles WHERE user_id = u.id) AS "papeis",
                  created_at AS "criadaEm", updated_at AS "alteradaEm"
                FROM users u WHERE id = :user""", user));
        data.put("perfil", rows.one("""
                SELECT university_course AS "curso", experience_level AS "experiencia",
                  starting_point AS "comoQuisComecar", goals AS "objetivos", prior_knowledge AS "assuntosConhecidos",
                  timezone AS "fuso", daily_goal_minutes AS "minutosPorDia", onboarding_completed_at AS "preenchidoEm"
                FROM student_profiles WHERE user_id = :user""", user));
        data.put("aceites", rows.list("""
                SELECT document AS "documento", version AS "versao", accepted_at AS "aceitoEm"
                FROM user_consents WHERE user_id = :user ORDER BY accepted_at, document""", user));
        return data;
    }

    /** A linha em users continua, sem nada da pessoa, porque as estatísticas e o conteúdo escrito apontam para ela. */
    @Override
    public void erase(UUID user) {
        for (String table : List.of("user_identities", "user_tokens", "user_consents", "user_roles",
                "student_profiles")) {
            jdbc.sql("DELETE FROM " + table + " WHERE user_id = :user").param("user", user).update();
        }
        jdbc.sql("""
                        UPDATE users SET status = 'DELETED', name = :name, email = NULL, password_hash = NULL,
                          email_verified_at = NULL, updated_at = now()
                        WHERE id = :user""")
                .param("name", DELETED_NAME)
                .param("user", user)
                .update();
    }
}
