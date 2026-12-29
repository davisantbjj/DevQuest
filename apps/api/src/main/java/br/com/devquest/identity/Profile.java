package br.com.devquest.identity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Perfil de estudo ({@code Profile} no openapi.yaml). Objetivos e assuntos conhecidos são códigos curtos
 * escolhidos pela tela, como {@code primeiro-emprego}.
 */
record Profile(
        @Size(max = 120, message = "O nome do curso precisa ter até 120 letras.")
        @Pattern(regexp = "\\P{Cntrl}*", message = "O nome do curso tem um caractere inválido.")
        String universityCourse,

        @NotNull(message = "Escolha uma opção.") StartingPoint startingPoint,

        @NotNull(message = "Escolha uma opção.") ExperienceLevel experienceLevel,

        @NotNull @Size(max = 10) List<@NotNull @Pattern(regexp = CODE) String> goals,

        @NotNull @Size(max = 20) List<@NotNull @Pattern(regexp = CODE) String> priorKnowledge,

        @Timezone String timezone,

        @NotNull(message = Profile.INVALID_MINUTES)
        @Min(value = 5, message = Profile.INVALID_MINUTES)
        @Max(value = 240, message = Profile.INVALID_MINUTES)
        Integer dailyGoalMinutes) {

    static final String CODE = "[a-z0-9]+(-[a-z0-9]+)*";
    static final String INVALID_MINUTES = "Escolha de 5 a 240 minutos por dia.";

    enum StartingPoint {
        FROM_SCRATCH,
        LEVEL_ASSESSMENT,
        CHOOSE_PATHS
    }

    enum ExperienceLevel {
        BEGINNER,
        BASIC,
        INTERMEDIATE,
        ADVANCED
    }

    Profile {
        universityCourse = universityCourse == null || universityCourse.isBlank() ? null : universityCourse.strip();
    }
}
