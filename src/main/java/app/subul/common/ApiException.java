package app.subul.common;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * An error the client can act on. Rendered as RFC 9457 problem+json by {@link GlobalExceptionHandler}.
 * <p>
 * When the error is about one request field, build it with {@link #badRequest(String, String)}: the
 * response then carries {@code errors: {field: message}}, the same shape bean validation produces, so the
 * app can show the message next to that field.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final Map<String, String> fieldErrors;

    public ApiException(HttpStatus status, String message) {
        this(status, message, Map.of());
    }

    public ApiException(HttpStatus status, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public HttpStatus status() {
        return status;
    }

    /** Field name -> message; empty when the error is not about one field. */
    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, what + " not found");
    }

    /** A 400 that is not about one field (e.g. the request as a whole is inconsistent). */
    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    /** A 400 about one request field, e.g. {@code badRequest("url", "Not a valid http(s) link")}. */
    public static ApiException badRequest(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, Map.of(field, message));
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, message);
    }
}
