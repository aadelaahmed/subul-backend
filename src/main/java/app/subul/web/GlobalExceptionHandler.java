package app.subul.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import app.subul.domain.DomainException;

/**
 * Turns every error into RFC 9457 problem+json. Refused database writes arrive here already as a
 * {@link DomainException} CONFLICT (the persistence adapter translates them), so the web knows nothing of SQL.
 * <p>
 * Extending {@link ResponseEntityExceptionHandler} keeps Spring MVC's standard answers (bad JSON, wrong
 * method, missing parameter...) and lets us add one thing clients need: for a 400 about specific fields,
 * from bean validation or from a business rule ({@link DomainException#invalid(String, String)}), an
 * {@code errors} object mapping each bad field to its message, so a form can show it next to the field.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomain(DomainException e) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(statusOf(e.reason()), e.getMessage());
        if (!e.fieldErrors().isEmpty()) {
            // Same shape as bean validation below: {"errors": {"url": "..."}}.
            body.setProperty("errors", new LinkedHashMap<>(e.fieldErrors()));
        }
        return body;
    }

    /** The one place a rule's reason becomes an HTTP status. */
    static HttpStatus statusOf(DomainException.Reason reason) {
        return switch (reason) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case LIMIT_REACHED -> HttpStatus.TOO_MANY_REQUESTS;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail body = ex.getBody();
        if (!errors.isEmpty()) {
            Map.Entry<String, String> first = errors.entrySet().iterator().next();
            body.setDetail(first.getKey() + ": " + first.getValue());
            body.setProperty("errors", errors);
        }
        return handleExceptionInternal(ex, body, headers, status, request);
    }
}
