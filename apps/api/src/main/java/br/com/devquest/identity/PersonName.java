package br.com.devquest.identity;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Regras do nome de uma pessoa, no cadastro e no perfil. */
@NotNull(message = "Digite seu nome.")
@Size(min = 2, max = PersonName.MAX_LENGTH, message = "O nome precisa ter de 2 a 120 letras.")
@Pattern(regexp = "\\P{Cntrl}*", message = "O nome tem um caractere inválido.")
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@interface PersonName {

    int MAX_LENGTH = 120;

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
