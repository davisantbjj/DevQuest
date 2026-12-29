package br.com.devquest.shared.error;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Erro previsto de uma regra do sistema. O frontend decide pelo {@code code}, nunca pelo texto.
 * A mensagem vai para o usuário: não coloque nela dados de outras pessoas.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final transient List<FieldProblem> fields;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of());
    }

    /** Para uma regra que aponta os campos errados, como faz a validação. */
    public ApiException(HttpStatus status, String code, String message, List<FieldProblem> fields) {
        super(message);
        this.status = status;
        this.code = code;
        this.fields = fields;
    }

    /** Um campo inválido que a validação do pedido não consegue conferir sozinha. */
    public static ApiException invalidField(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message,
                List.of(new FieldProblem(field, message)));
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Este item não existe mais.");
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<FieldProblem> fields() {
        return fields;
    }
}
