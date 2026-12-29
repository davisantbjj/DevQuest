package br.com.devquest.identity;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.ZoneId;

/** Nome de fuso da IANA, como {@code America/Sao_Paulo}. */
@Constraint(validatedBy = Timezone.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@interface Timezone {

    String message() default "Escolha um fuso horário da lista.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<Timezone, String> {

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            return value != null && ZoneId.getAvailableZoneIds().contains(value);
        }
    }
}
