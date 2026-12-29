package br.com.devquest.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StreakTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);

    @Test
    void diasSeguidosSomamEOMesmoDiaContaUmaVez() {
        Streak streak = Streak.NONE.studied(MONDAY).studied(MONDAY).studied(MONDAY.plusDays(1));
        assertThat(streak).isEqualTo(new Streak(2, 2, MONDAY.plusDays(1)));
    }

    @Test
    void umDiaSemEstudoZeraMasORecordeFica() {
        Streak streak = Streak.NONE.studied(MONDAY).studied(MONDAY.plusDays(1));
        LocalDate last = streak.lastDay();
        assertThat(streak.on(last)).isEqualTo(2);
        assertThat(streak.on(last.plusDays(1))).isEqualTo(2);
        assertThat(streak.studiedOn(last)).isTrue();
        assertThat(streak.studiedOn(last.plusDays(1))).isFalse();
        assertThat(streak.on(last.plusDays(2))).isZero();
        assertThat(streak.studied(last.plusDays(2))).isEqualTo(new Streak(1, 2, last.plusDays(2)));
    }

    @Test
    void mudarParaUmFusoAtrasadoNaoReescreveASequencia() {
        Streak streak = Streak.NONE.studied(MONDAY).studied(MONDAY.plusDays(1));
        assertThat(streak.studied(MONDAY)).isEqualTo(streak);
        assertThat(streak.on(MONDAY)).isEqualTo(2);
        assertThat(streak.studied(MONDAY.plusDays(2)).current()).isEqualTo(3);
    }

    @Test
    void quemNuncaEstudouNaoTemSequencia() {
        assertThat(Streak.NONE.on(MONDAY)).isZero();
        assertThat(Streak.NONE.studiedOn(MONDAY)).isFalse();
    }
}
