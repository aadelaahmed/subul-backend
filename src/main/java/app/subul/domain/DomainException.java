package app.subul.domain;

import java.util.Map;

/**
 * A rule said no, in words the client can act on. The core knows nothing about HTTP: the web layer
 * ({@code app.subul.web.GlobalExceptionHandler}) turns each {@link Reason} into a status and RFC 9457
 * problem+json.
 * <p>
 * When the error is about one input field, build it with {@link #invalid(String, String)}: the response then
 * carries {@code errors: {field: message}}, the same shape bean validation produces, so the app can show the
 * message next to that field.
 */
public class DomainException extends RuntimeException {

    /** Why the request was refused. The web layer maps each one to an HTTP status. */
    public enum Reason {
        /** The input breaks a rule (400). */
        INVALID,
        /** The caller must sign in, or their account is gone (401). */
        UNAUTHENTICATED,
        /** No such thing, or not visible to this caller (404). */
        NOT_FOUND,
        /** The current state does not allow it, e.g. already reviewed (409). */
        CONFLICT,
        /** A per-user limit is reached, e.g. suggestions per day (429). */
        LIMIT_REACHED,
        /** A feature is not set up on this server, e.g. a sign-in provider (503). */
        UNAVAILABLE
    }

    private final Reason reason;
    private final Map<String, String> fieldErrors;

    public DomainException(Reason reason, String message) {
        this(reason, message, Map.of());
    }

    public DomainException(Reason reason, String message, Map<String, String> fieldErrors) {
        super(message);
        this.reason = reason;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Reason reason() {
        return reason;
    }

    /** Field name -> message; empty when the error is not about one field. */
    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }

    public static DomainException notFound(String what) {
        return new DomainException(Reason.NOT_FOUND, what + " not found");
    }

    /** Invalid input that is not about one field (e.g. the request as a whole is inconsistent). */
    public static DomainException invalid(String message) {
        return new DomainException(Reason.INVALID, message);
    }

    /** Invalid input in one field, e.g. {@code invalid("url", "Not a valid http(s) link")}. */
    public static DomainException invalid(String field, String message) {
        return new DomainException(Reason.INVALID, message, Map.of(field, message));
    }

    public static DomainException conflict(String message) {
        return new DomainException(Reason.CONFLICT, message);
    }

    public static DomainException unauthenticated(String message) {
        return new DomainException(Reason.UNAUTHENTICATED, message);
    }

    public static DomainException limitReached(String message) {
        return new DomainException(Reason.LIMIT_REACHED, message);
    }

    public static DomainException unavailable(String message) {
        return new DomainException(Reason.UNAVAILABLE, message);
    }
}
