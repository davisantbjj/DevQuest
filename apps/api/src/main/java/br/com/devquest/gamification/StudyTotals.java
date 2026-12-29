package br.com.devquest.gamification;

import java.time.LocalDate;
import java.util.UUID;

/**
 * O que o aluno já estudou, para medir as conquistas e as missões. Quem responde é assessment, que conhece as passagens; assim, este
 * módulo não depende dele.
 */
public interface StudyTotals {

    /**
     * @param lessons lições concluídas, sem contar repetições
     * @param perfectLessons as que tiveram tudo certo de primeira já na primeira passagem
     * @param paths trilhas concluídas
     * @param masteredSkills habilidades dominadas
     */
    record Totals(int lessons, int perfectLessons, int paths, int masteredSkills) {
    }

    Totals of(UUID user);

    /** Quantas questões o aluno tem para revisar neste dia. */
    int reviewsDue(UUID user, LocalDate today);
}
