package app.subul.infrastructure.youtube;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import app.subul.application.catalog.VideoMetadataClient;
import app.subul.domain.catalog.VideoMetadata;

/**
 * Reads video metadata from the YouTube Data API v3 ({@code videos.list}, 1 quota unit per call).
 * Without an API key it returns empty, and callers fall back to what the link alone tells us.
 */
@Component
public class YouTubeClient implements VideoMetadataClient {

    private static final Logger log = LoggerFactory.getLogger(YouTubeClient.class);

    private final YouTubeProperties config;
    private final RestClient http;

    static final String BASE_URL = "https://www.googleapis.com/youtube/v3";

    @Autowired
    public YouTubeClient(YouTubeProperties config) {
        this(config, RestClient.builder());
    }

    /** Tests pass a builder bound to a mock server. */
    YouTubeClient(YouTubeProperties config, RestClient.Builder builder) {
        this.config = config == null ? new YouTubeProperties(null) : config;
        this.http = builder.baseUrl(BASE_URL).build();
    }

    @Override
    public Optional<VideoMetadata> fetch(String videoId) {
        if (!config.enabled()) {
            log.debug("YouTube API key not set; skipping metadata for {}", videoId);
            return Optional.empty();
        }
        try {
            Response body = http.get()
                    .uri(b -> b.path("/videos")
                            .queryParam("part", "snippet,contentDetails")
                            .queryParam("id", videoId)
                            .queryParam("key", config.apiKey())
                            .build())
                    .retrieve()
                    .body(Response.class);
            if (body == null || body.items() == null || body.items().isEmpty()) {
                return Optional.empty();
            }
            Item item = body.items().get(0);
            Snippet s = item.snippet();
            return Optional.of(new VideoMetadata(
                    s == null ? null : s.title(),
                    s == null ? null : s.channelTitle(),
                    item.contentDetails() == null ? null : YouTubeDurations.toSeconds(item.contentDetails().duration()),
                    s == null ? null : bestThumbnail(s.thumbnails())));
        } catch (RestClientException e) {
            // Metadata is a nice-to-have; never block an admin action because YouTube is slow or down.
            log.warn("YouTube metadata lookup failed for {}: {}", videoId, e.getMessage());
            return Optional.empty();
        }
    }

    private static String bestThumbnail(Map<String, Thumbnail> thumbnails) {
        if (thumbnails == null) {
            return null;
        }
        for (String size : List.of("maxres", "standard", "high", "medium", "default")) {
            Thumbnail t = thumbnails.get(size);
            if (t != null && t.url() != null) {
                return t.url();
            }
        }
        return null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Item> items) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String id, Snippet snippet, ContentDetails contentDetails) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Snippet(String title, String channelTitle, Map<String, Thumbnail> thumbnails) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ContentDetails(String duration) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Thumbnail(String url) {
    }
}
