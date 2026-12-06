package app.subul.infrastructure.auth;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The token settings under {@code app.auth.*}: our signing secret ({@code SUBUL_JWT_SECRET}) and token life,
 * and the app ids Google and Apple tokens must be issued for ({@code SUBUL_GOOGLE_CLIENT_IDS},
 * {@code SUBUL_APPLE_AUDIENCES}). The account rules under the same prefix are in
 * {@code application.account.AccountSettings}.
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(
        String jwtSecret,
        @DefaultValue("14d") Duration tokenTtl,
        @DefaultValue List<String> googleClientIds,
        @DefaultValue List<String> appleAudiences) {
}
