package app.subul.web.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The per-address limit on sign-in ({@code POST /api/v1/auth/*}), audit P2-5.
 * <p>
 * Each client address has a bucket of {@code burst} attempts that refills at {@code perMinute}. Sign-in
 * needs a valid Google or Apple ID token, so guessing is not possible; the limit protects the server
 * from load. Keep it generous: many phones on one mobile network can share an address.
 */
@ConfigurationProperties("app.auth-rate-limit")
public record AuthRateLimitProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("20") int burst,
        @DefaultValue("20") int perMinute) {

    public AuthRateLimitProperties {
        if (burst < 1) {
            throw new IllegalArgumentException("app.auth-rate-limit.burst must be at least 1, got " + burst);
        }
        if (perMinute < 1) {
            throw new IllegalArgumentException("app.auth-rate-limit.per-minute must be at least 1, got " + perMinute);
        }
    }
}
