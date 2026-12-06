package app.subul.application.shared;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import app.subul.domain.DomainException;

/**
 * Opaque keyset-pagination cursor: the (sort key, id) of the last row the client saw.
 * Encoded as URL-safe base64 so clients treat it as a token, not something to build.
 */
public record Cursor(long sortKey, long id) {

    /** Start of the list: sorts before every real row. */
    public static final Cursor START = new Cursor(Long.MIN_VALUE, Long.MIN_VALUE);

    public String encode() {
        String raw = sortKey + ":" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Parses a cursor from the client. Null or blank means "first page". */
    public static Cursor decode(String token) {
        if (token == null || token.isBlank()) {
            return START;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
            int colon = raw.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("missing separator");
            }
            return new Cursor(Long.parseLong(raw.substring(0, colon)), Long.parseLong(raw.substring(colon + 1)));
        } catch (IllegalArgumentException e) {
            throw DomainException.invalid("cursor", "Invalid cursor");
        }
    }
}
