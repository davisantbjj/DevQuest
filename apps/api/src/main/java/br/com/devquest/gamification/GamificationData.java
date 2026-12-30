package br.com.devquest.gamification;

import br.com.devquest.identity.PersonalData;
import br.com.devquest.identity.PersonalRows;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** XP, dias de estudo, conquistas e missões. */
@Component
class GamificationData implements PersonalData {

    private final JdbcClient jdbc;
    private final PersonalRows rows;

    GamificationData(JdbcClient jdbc, PersonalRows rows) {
        this.jdbc = jdbc;
        this.rows = rows;
    }

    @Override
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("pontos", rows.one("""
                SELECT total_xp AS "xpTotal", current_streak AS "ultimaSequencia", longest_streak AS "maiorSequencia",
                  last_activity_date AS "ultimoDiaDeEstudo"
                FROM student_stats WHERE user_id = :user""", user));
        data.put("ganhosDeXp", rows.list("""
                SELECT amount AS "xp", source_type AS "origem", reason AS "motivo", created_at AS "em"
                FROM xp_transactions WHERE user_id = :user ORDER BY created_at""", user));
        data.put("diasDeEstudo", rows.list("""
                SELECT activity_date AS "dia", lessons_completed AS "licoes", reviews_done AS "revisoes"
                FROM daily_activity WHERE user_id = :user ORDER BY activity_date""", user));
        data.put("conquistas", rows.list("""
                SELECT a.title AS "titulo", u.unlocked_at AS "em"
                FROM user_achievements u JOIN achievements a ON a.id = u.achievement_id
                WHERE u.user_id = :user ORDER BY u.unlocked_at""", user));
        data.put("missoes", rows.list("""
                SELECT t.title AS "titulo", m.period_start AS "inicio", m.progress AS "progresso", m.target AS "meta",
                  m.completed_at AS "cumpridaEm"
                FROM user_missions m JOIN mission_templates t ON t.id = m.template_id
                WHERE m.user_id = :user ORDER BY m.period_start, t.code""", user));
        return data;
    }

    /** Nada disto mede as lições: só servia à própria pessoa. */
    @Override
    public void erase(UUID user) {
        for (String table : List.of("user_missions", "user_achievements", "daily_activity", "xp_transactions",
                "student_stats")) {
            jdbc.sql("DELETE FROM " + table + " WHERE user_id = :user").param("user", user).update();
        }
    }
}
