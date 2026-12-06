package app.subul.infrastructure.youtube;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code app.youtube.api-key} (env {@code YOUTUBE_API_KEY}). Without it no metadata is fetched. */
@ConfigurationProperties("app.youtube")
public record YouTubeProperties(String apiKey) {

    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank();
    }
}
