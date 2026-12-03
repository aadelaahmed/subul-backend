package app.subul.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Everything under {@code app.*} in application.yml, bound once and validated at startup.
 */
@ConfigurationProperties("app")
public record AppProperties(Auth auth, Submissions submissions, YouTube youtube, @DefaultValue Videos videos) {

    public record Auth(
            String jwtSecret,
            @DefaultValue("14d") Duration tokenTtl,
            @DefaultValue List<String> googleClientIds,
            @DefaultValue List<String> appleAudiences,
            @DefaultValue List<String> adminEmails,
            @DefaultValue("false") boolean devLoginEnabled) {
    }

    public record Submissions(
            @DefaultValue("7d") Duration reviewWindow,
            @DefaultValue("20") int maxPerDay) {
    }

    /** Which sites' links are accepted; empty = any http(s) link. */
    public record Videos(@DefaultValue List<String> allowedHosts) {
    }

    public record YouTube(String apiKey) {

        public boolean enabled() {
            return apiKey != null && !apiKey.isBlank();
        }
    }
}
