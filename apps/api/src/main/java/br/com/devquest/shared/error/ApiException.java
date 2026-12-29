package br.com.devquest.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Erro previsto de uma regra do sistema. O frontend decide pelo {@code code}, nunca pelo texto.
 * A mensagem vai para o usuário: não coloque nela dados de outras pessoas.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
