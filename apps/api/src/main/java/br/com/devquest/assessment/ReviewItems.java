package br.com.devquest.assessment;

import br.com.devquest.content.StudyLessons;
import br.com.devquest.identity.StudentTimezones;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Quando cada questão errada volta para o aluno. Segue o question_key, que é o mesmo em todas as versões dela. */
@Repository
class ReviewItems {

    private final JdbcClient jdbc;
    private final StudyLessons lessons;
    private final StudentTimezones timezones;

    ReviewItems(JdbcClient jdbc, StudyLessons lessons, StudentTimezones timezones) {
        this.jdbc = jdbc;
        this.lessons = lessons;
        this.timezones = timezones;
    }

    record Item(UUID key, int intervalDays, LocalDate dueOn) {

        /** Cada acerto afasta a próxima vez; um erro recomeça. */
        Item reviewed(boolean correct, LocalDate today) {
            int next = correct ? longer(intervalDays) : 1;
            return new Item(key, next, today.plusDays(next));
        }

        private static int longer(int days) {
            if (days < 3) {
                return 3;
            }
            if (days < 7) {
                return 7;
            }
            return days < 14 ? 14 : 30;
        }
    }

    /** @param question a versão da questão que está no ar */
    record Due(UUID question, UUID key, LocalDate dueOn) {
    }

    LocalDate today(UUID user) {
        return timezones.day(user, Instant.now());
    }

    /** Errou de primeira na lição: volta amanhã, mesmo que já estivesse na revisão com um intervalo maior. */
    void missed(UUID user, UUID lesson, UUID key) {
        jdbc.sql("""
                        INSERT INTO review_items (user_id, lesson_id, question_key, interval_days, due_on)
                        VALUES (:user, :lesson, :key, 1, :due)
                        ON CONFLICT (user_id, question_key) DO UPDATE SET interval_days = 1, due_on = excluded.due_on""")
                .param("user", user)
                .param("lesson", lesson)
                .param("key", key)
                .param("due", today(user).plusDays(1))
                .update();
    }

    /** Da mais atrasada para a mais nova. A questão que saiu do ar espera, sem aparecer. */
    List<Due> due(UUID user, LocalDate today) {
        List<Item> items = jdbc.sql("""
                        SELECT question_key AS key, interval_days, due_on FROM review_items
                        WHERE user_id = :user AND due_on <= :today ORDER BY due_on, lesson_id, question_key""")
                .param("user", user)
                .param("today", today)
                .query(Item.class).list();
        Map<UUID, UUID> onAir = lessons.questionsOnAir(items.stream().map(Item::key).toList());
        return items.stream().filter(item -> onAir.containsKey(item.key()))
                .map(item -> new Due(onAir.get(item.key()), item.key(), item.dueOn())).toList();
    }

    /** Segura a questão até o fim da transação: dois envios ao mesmo tempo são corrigidos um depois do outro. */
    Optional<Item> hold(UUID user, UUID key) {
        return jdbc.sql("""
                        SELECT question_key AS key, interval_days, due_on FROM review_items
                        WHERE user_id = :user AND question_key = :key FOR UPDATE""")
                .param("user", user)
                .param("key", key)
                .query(Item.class).optional();
    }

    void save(UUID user, Item item) {
        jdbc.sql("""
                        UPDATE review_items SET interval_days = :days, due_on = :due
                        WHERE user_id = :user AND question_key = :key""")
                .param("days", item.intervalDays())
                .param("due", item.dueOn())
                .param("user", user)
                .param("key", item.key())
                .update();
    }
}
