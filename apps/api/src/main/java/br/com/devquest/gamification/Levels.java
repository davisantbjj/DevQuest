package br.com.devquest.gamification;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** O nível não é guardado: sai do XP total pela tabela level_rules, que pode ser ajustada. */
@Service
class Levels {

    private final JdbcClient jdbc;

    Levels(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param xpRequired o XP total que abre este nível
     * @param xpForNext o XP total que abre o próximo; null no último
     */
    record Level(int number, String title, int xpRequired, Integer xpForNext) {
    }

    Level at(int totalXp) {
        return jdbc.sql("""
                        SELECT level, title, xp_required,
                          (SELECT min(n.xp_required) FROM level_rules n WHERE n.xp_required > r.xp_required) AS next
                        FROM level_rules r WHERE xp_required <= :xp ORDER BY xp_required DESC LIMIT 1""")
                .param("xp", totalXp)
                .query((row, number) -> new Level(row.getInt("level"), row.getString("title"),
                        row.getInt("xp_required"), row.getObject("next", Integer.class)))
                .single();
    }
}
