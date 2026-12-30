package br.com.devquest.shared.error;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;

/** Converte todo erro da API no formato {@code Problem} do openapi.yaml (RFC 9457). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private record Description(String code, String title) {
    }

    private static final Map<Integer, Description> DESCRIPTIONS = Map.of(
            400, new Description("INVALID_REQUEST", "Dados inválidos"),
            401, new Description("UNAUTHENTICATED", "Sem sessão válida"),
            403, new Description("FORBIDDEN", "Sem permissão"),
            404, new Description("NOT_FOUND", "Não encontrado"),
            405, new Description("METHOD_NOT_ALLOWED", "Método não permitido"),
            409, new Description("CONFLICT", "Conflito com o estado atual"),
            410, new Description("GONE", "Não vale mais"),
            413, new Description("PAYLOAD_TOO_LARGE", "Arquivo grande demais"),
            415, new Description("UNSUPPORTED_MEDIA_TYPE", "Formato não aceito"),
            429, new Description("TOO_MANY_REQUESTS", "Muitas tentativas"));

    private static final Description CLIENT_ERROR = new Description("REQUEST_FAILED", "Pedido recusado");
    private static final Description SERVER_ERROR = new Description("INTERNAL_ERROR", "Erro interno");

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApiException(ApiException ex) {
        ProblemDetail problem = problem(ex.status());
        problem.setProperty("code", ex.code());
        problem.setDetail(ex.getMessage());
        if (!ex.fields().isEmpty()) {
            problem.setProperty("errors", ex.fields());
        }
        HttpHeaders headers = new HttpHeaders();
        if (ex instanceof TooManyAttemptsException tooMany) {
            headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(tooMany.retryAfterSeconds()));
        }
        return respond(problem, headers);
    }

    /** Recusa de {@code @PreAuthorize}, que acontece dentro do controller e não passa pelos filtros. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
        return respond(problem(HttpStatus.FORBIDDEN), new HttpHeaders());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex) {
        logUnexpected(ex);
        return respond(problem(HttpStatus.INTERNAL_SERVER_ERROR), new HttpHeaders());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .toList();
        ProblemDetail problem = problem(status);
        problem.setProperty("code", "VALIDATION_FAILED");
        problem.setProperty("errors", errors);
        return respond(problem, headers);
    }

    /** Erros do próprio Spring. O texto original fica de fora, porque pode repetir o que foi enviado. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            logUnexpected(ex);
        }
        return respond(problem(status), headers);
    }

    /** Quem sai da página antes de a resposta terminar também cai aqui, e não há o que investigar. */
    private static void logUnexpected(Exception ex) {
        if (!DisconnectedClientHelper.isClientDisconnectedException(ex)) {
            log.error("Erro não tratado", ex);
        }
    }

    private static ProblemDetail problem(HttpStatusCode status) {
        Description description = DESCRIPTIONS.getOrDefault(
                status.value(), status.is5xxServerError() ? SERVER_ERROR : CLIENT_ERROR);
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(description.title());
        problem.setProperty("code", description.code());
        return problem;
    }

    private static ResponseEntity<Object> respond(ProblemDetail problem, HttpHeaders headers) {
        return ResponseEntity.status(problem.getStatus())
                .headers(headers)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
