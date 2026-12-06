package app.subul.web.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which browser origins may call the API ({@code app.cors.allowed-origins}, env SUBUL_CORS_ORIGINS).
 * <p>
 * Only browsers enforce CORS: the Flutter app on Android and iOS never needs an entry here. A web front
 * end, an admin panel or Flutter web does. Entries are origin patterns, e.g. {@code https://subul.app}
 * or {@code http://localhost:*}. Empty (the default) means no browser origin is allowed.
 */
@ConfigurationProperties("app.cors")
public record CorsProperties(@DefaultValue List<String> allowedOrigins) {
}
