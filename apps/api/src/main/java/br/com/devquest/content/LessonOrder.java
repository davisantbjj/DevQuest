package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Garante que toda lição possa ser aberta um dia. Cada lição exige a anterior da mesma trilha e os pré-requisitos
 * extras dela; um círculo entre essas exigências trancaria todas as lições dele para sempre.
 */
@Component
class LessonOrder {

    private final JdbcClient jdbc;

    LessonOrder(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Need(UUID lessonId, UUID neededId) {
    }

    /** Confere o que a transação acabou de gravar. Uma por vez: duas simultâneas fechariam um círculo sem se verem. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireNoCycle() {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('devquest.lesson-order'))").query().listOfRows();
        Map<UUID, List<UUID>> needs = new HashMap<>();
        jdbc.sql("""
                        SELECT * FROM (
                          SELECT l.id AS lesson_id, lag(l.id) OVER (PARTITION BY m.path_id
                            ORDER BY m.position, u.position, l.position) AS needed_id
                          FROM lessons l JOIN units u ON u.id = l.unit_id JOIN modules m ON m.id = u.module_id
                          WHERE l.archived_at IS NULL) AS previous
                        WHERE needed_id IS NOT NULL
                        UNION ALL
                        SELECT r.lesson_id, r.prerequisite_lesson_id FROM lesson_prerequisites r
                          JOIN lessons l ON l.id = r.lesson_id AND l.archived_at IS NULL
                          JOIN lessons n ON n.id = r.prerequisite_lesson_id AND n.archived_at IS NULL""")
                .query(Need.class).list()
                .forEach(need -> needs.computeIfAbsent(need.lessonId(), key -> new ArrayList<>())
                        .add(need.neededId()));
        if (hasCycle(needs)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PREREQUISITE_CYCLE",
                    "Assim, uma lição exigiria outra que só abre depois dela. Confira os pré-requisitos e a ordem.");
        }
    }

    /** Tira, uma a uma, as lições que já podem ser abertas. Se sobrar alguma, ela está em um círculo ou atrás dele. */
    static boolean hasCycle(Map<UUID, List<UUID>> needs) {
        Map<UUID, Integer> missing = new HashMap<>();
        Map<UUID, List<UUID>> neededBy = new HashMap<>();
        Set<UUID> all = new HashSet<>(needs.keySet());
        needs.forEach((lesson, needed) -> {
            missing.put(lesson, needed.size());
            all.addAll(needed);
            needed.forEach(id -> neededBy.computeIfAbsent(id, key -> new ArrayList<>()).add(lesson));
        });
        List<UUID> open = new ArrayList<>(all.stream().filter(id -> !missing.containsKey(id)).toList());
        int opened = 0;
        while (!open.isEmpty()) {
            opened++;
            for (UUID next : neededBy.getOrDefault(open.removeLast(), List.of())) {
                if (missing.merge(next, -1, Integer::sum) == 0) {
                    open.add(next);
                }
            }
        }
        return opened < all.size();
    }
}
