package br.com.devquest.gamification;

import java.time.LocalDate;

/**
 * Dias seguidos de estudo, no fuso do aluno.
 *
 * @param current a sequência que terminou em lastDay; use {@link #on} para saber se ela ainda vale
 * @param lastDay null para quem nunca estudou
 */
record Streak(int current, int longest, LocalDate lastDay) {

    static final Streak NONE = new Streak(0, 0, null);

    /**
     * Um dia só conta uma vez. Quem muda para um fuso atrasado pode estudar em um dia que já contou, ou antes dele: a
     * sequência fica como está.
     */
    Streak studied(LocalDate day) {
        if (lastDay != null && !day.isAfter(lastDay)) {
            return this;
        }
        int next = day.minusDays(1).equals(lastDay) ? current + 1 : 1;
        return new Streak(next, Math.max(longest, next), day);
    }

    /** Vale até o fim do dia seguinte ao último estudado; depois disso, zera. */
    int on(LocalDate today) {
        return lastDay == null || lastDay.isBefore(today.minusDays(1)) ? 0 : current;
    }

    boolean studiedOn(LocalDate today) {
        return lastDay != null && !lastDay.isBefore(today);
    }
}
