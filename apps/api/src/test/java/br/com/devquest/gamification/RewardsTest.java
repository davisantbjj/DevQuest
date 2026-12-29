package br.com.devquest.gamification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import br.com.devquest.IntegrationTest;
import br.com.devquest.gamification.Achievements.Achievement;
import br.com.devquest.gamification.Missions.Mission;
import br.com.devquest.gamification.Rewards.LessonCompletion;
import br.com.devquest.gamification.Rewards.Stats;
import br.com.devquest.identity.AccountFlow;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Chama as regras com a hora escolhida pelo teste. */
@IntegrationTest
@Import(AccountFlow.class)
class RewardsTest {

    /** 23h59 de 28 de dezembro em São Paulo. */
    private static final Instant BEFORE_MIDNIGHT = Instant.parse("2026-12-29T02:59:00Z");
    private static final Instant AFTER_MIDNIGHT = BEFORE_MIDNIGHT.plus(2, ChronoUnit.MINUTES);

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private Rewards rewards;

    @Autowired
    private Achievements achievements;

    @Autowired
    private Levels levels;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    private UUID user;

    @BeforeEach
    void cadastra() throws Exception {
        user = jdbc.sql("SELECT id FROM users WHERE email = ?").param(accounts.registerActive())
                .query(UUID.class).single();
    }

    @Test
    void aVezDaMeiaNoiteSegueOFusoDoAluno() {
        study(BEFORE_MIDNIGHT);
        study(AFTER_MIDNIGHT);
        assertThat(rewards.stats(user, AFTER_MIDNIGHT)).extracting(Stats::currentStreak, Stats::studiedToday)
                .containsExactly(2, true);
        assertThat(days()).containsExactly("2026-12-28", "2026-12-29");

        // Sem estudar no dia 30, a sequência ainda vale; no dia 31, zera.
        Instant tomorrow = AFTER_MIDNIGHT.plus(1, ChronoUnit.DAYS);
        assertThat(rewards.stats(user, tomorrow)).extracting(Stats::currentStreak, Stats::studiedToday)
                .containsExactly(2, false);
        assertThat(rewards.stats(user, tomorrow.plus(1, ChronoUnit.DAYS)))
                .extracting(Stats::currentStreak, Stats::longestStreak).containsExactly(0, 2);
    }

    @Test
    void outroFusoContaOutrosDiasSemReescreverOsAntigos() {
        profile("Asia/Tokyo");
        study(BEFORE_MIDNIGHT);
        study(AFTER_MIDNIGHT);
        assertThat(days()).containsExactly("2026-12-29");
        profile("America/Sao_Paulo");
        // Ainda é dia 28 em São Paulo: a sequência não volta atrás.
        study(BEFORE_MIDNIGHT);
        assertThat(rewards.stats(user, BEFORE_MIDNIGHT).currentStreak()).isEqualTo(1);
        study(AFTER_MIDNIGHT.plus(1, ChronoUnit.DAYS));
        assertThat(rewards.stats(user, AFTER_MIDNIGHT.plus(1, ChronoUnit.DAYS)).currentStreak()).isEqualTo(2);
    }

    @Test
    void seteDiasSeguidosEntregamAConquistaUmaVezEElaFica() {
        for (int day = 0; day < 7; day++) {
            Instant at = BEFORE_MIDNIGHT.plus(day, ChronoUnit.DAYS);
            assertThat(achievement(at).progress()).isEqualTo(day);
            study(at);
        }
        Instant seventh = BEFORE_MIDNIGHT.plus(6, ChronoUnit.DAYS);
        assertThat(rewards.milestones(user, seventh).achievements()).extracting(Achievement::code)
                .containsExactly("STREAK_7");
        study(seventh.plus(1, ChronoUnit.DAYS));
        assertThat(rewards.milestones(user, seventh.plus(1, ChronoUnit.DAYS)).achievements()).isEmpty();
        assertThat(achievement(seventh.plus(30, ChronoUnit.DAYS))).satisfies(kept -> {
            assertThat(kept.unlockedAt()).isEqualTo(seventh);
            assertThat(kept.progress()).isEqualTo(7);
        });
    }

    @Test
    void conquistaCriadaDepoisDoEstudoEEntregueAoAbrirALista() {
        study(BEFORE_MIDNIGHT);
        UUID id = jdbc.sql("""
                        INSERT INTO achievements (code, title, description, metric, threshold)
                        VALUES (gen_random_uuid(), 'Nova', 'Um dia.', 'STREAK_DAYS', 1) RETURNING id""")
                .query(UUID.class).single();
        try {
            assertThat(achievements.list(user, AFTER_MIDNIGHT).getFirst()).satisfies(first -> {
                assertThat(first.title()).isEqualTo("Nova");
                assertThat(first.unlockedAt()).isEqualTo(AFTER_MIDNIGHT);
            });
            jdbc.sql("UPDATE achievements SET active = false WHERE id = ?").param(id).update();
            assertThat(achievements.list(user, AFTER_MIDNIGHT)).extracting(Achievement::title).contains("Nova");
            assertThat(achievements.list(UUID.randomUUID(), AFTER_MIDNIGHT)).extracting(Achievement::title)
                    .doesNotContain("Nova");
        } finally {
            jdbc.sql("DELETE FROM user_achievements WHERE achievement_id = ?").param(id).update();
            jdbc.sql("DELETE FROM achievements WHERE id = ?").param(id).update();
        }
    }

    @Test
    void oNivelSaiDoXpTotal() {
        assertThat(levels.at(0)).isEqualTo(new Levels.Level(1, "Iniciante", 0, 50));
        assertThat(levels.at(49).number()).isEqualTo(1);
        assertThat(levels.at(50)).isEqualTo(new Levels.Level(2, "Iniciante", 50, 120));
        assertThat(levels.at(1_000_000)).satisfies(last -> {
            assertThat(last.number()).isEqualTo(20);
            assertThat(last.xpForNext()).isNull();
        });
    }

    @Test
    void aMissaoDoDiaPagaUmaVezEVoltaNoDiaSeguinte() {
        assertThat(rewards.missions(user, BEFORE_MIDNIGHT)).extracting(Mission::title, Mission::progress,
                Mission::endsAt).containsExactly(
                tuple("Conclua 1 lição hoje", 0, Instant.parse("2026-12-29T03:00:00Z")),
                // 28 de dezembro é segunda-feira.
                tuple("Conclua 5 lições nesta semana", 0, Instant.parse("2027-01-04T03:00:00Z")));
        study(BEFORE_MIDNIGHT);
        study(BEFORE_MIDNIGHT.plusSeconds(1));
        assertThat(rewards.completedMissions(user, BEFORE_MIDNIGHT)).extracting(Mission::title)
                .containsExactly("Conclua 1 lição hoje");
        assertThat(rewards.completedMissions(user, BEFORE_MIDNIGHT.plusSeconds(1))).isEmpty();
        assertThat(xp()).isEqualTo(5);
        assertThat(rewards.missions(user, AFTER_MIDNIGHT)).extracting(Mission::progress).containsExactly(0, 2);
        study(AFTER_MIDNIGHT);
        assertThat(xp()).isEqualTo(10);
    }

    @Test
    void aMissaoDaSemanaViraNaSegunda() {
        Instant sunday = Instant.parse("2027-01-04T02:59:00Z");
        for (int i = 0; i < 6; i++) {
            study(sunday.plusSeconds(i));
        }
        assertThat(rewards.completedMissions(user, sunday.plusSeconds(4))).extracting(Mission::title)
                .containsExactly("Conclua 5 lições nesta semana");
        assertThat(xp()).isEqualTo(25);
        assertThat(rewards.missions(user, sunday).getLast()).extracting(Mission::progress).isEqualTo(5);
        assertThat(rewards.missions(user, sunday.plusSeconds(120)).getLast())
                .extracting(Mission::progress, Mission::completedAt).containsExactly(0, null);
    }

    @Test
    void trocarDeFusoNaoPagaOMesmoDiaDeNovo() {
        study(BEFORE_MIDNIGHT);
        profile("Asia/Tokyo");
        study(BEFORE_MIDNIGHT);
        profile("America/Sao_Paulo");
        study(BEFORE_MIDNIGHT);
        assertThat(xp()).isEqualTo(10);
    }

    @Test
    void cincoRevisoesContamODia() {
        for (int i = 1; i <= 5; i++) {
            Instant at = BEFORE_MIDNIGHT.plusSeconds(i);
            transaction.executeWithoutResult(status -> rewards.reviewDone(user, at));
            assertThat(rewards.stats(user, at).currentStreak()).isEqualTo(i < 5 ? 0 : 1);
        }
    }

    private int xp() {
        return rewards.stats(user, BEFORE_MIDNIGHT).totalXp();
    }

    /** Uma lição que não paga XP também conta o dia. */
    private void study(Instant at) {
        transaction.executeWithoutResult(status -> rewards.lessonCompleted(
                new LessonCompletion(user, UUID.randomUUID(), UUID.randomUUID(), 0, true, false, at)));
    }

    private Achievement achievement(Instant now) {
        return achievements.list(user, now).stream().filter(one -> one.code().equals("STREAK_7")).findFirst()
                .orElseThrow();
    }

    private List<String> days() {
        return jdbc.sql("SELECT activity_date::text FROM daily_activity WHERE user_id = ? ORDER BY 1").param(user)
                .query(String.class).list();
    }

    private void profile(String timezone) {
        jdbc.sql("""
                        INSERT INTO student_profiles (user_id, experience_level, starting_point, timezone)
                        VALUES (?, 'BEGINNER', 'FROM_SCRATCH', ?)
                        ON CONFLICT (user_id) DO UPDATE SET timezone = excluded.timezone""")
                .params(user, timezone).update();
    }
}
