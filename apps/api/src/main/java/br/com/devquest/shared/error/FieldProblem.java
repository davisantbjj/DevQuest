package br.com.devquest.shared.error;

/** Um campo recusado na validação ({@code FieldError} no openapi.yaml). */
public record FieldProblem(String field, String message) {
}
