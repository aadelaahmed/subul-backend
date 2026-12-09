package app.subul.infrastructure.oembed;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import app.subul.application.catalog.LinkPreviewClient;
import app.subul.domain.catalog.VideoMetadata;

/**
 * Reads a link's title, author and picture from the site's public oEmbed endpoint. Free and keyless on SoundCloud
 * ({@code soundcloud.com/oembed}), Spotify ({@code open.spotify.com/oembed}) and YouTube ({@code youtube.com/oembed},
 * asked only when the YouTube Data API gave nothing, e.g. no {@code YOUTUBE_API_KEY}: doc 41); other sites either need
 * an account (Facebook, Instagram) or are not asked (TikTok's gives no title: yt-dlp reads those). oEmbed gives no
 * length, so these links never fill {@code duration_sec}.
 * <p>
 * A lookup is a nice-to-have: it is asked once, when the link is first added, with short timeouts, and any failure
 * just leaves the link without a picture (the app then shows Subul's default picture).
 */
@Component
public class OEmbedClient implements LinkPreviewClient {

    private static final Logger log = LoggerFactory.getLogger(OEmbedClient.class);

    static final String SOUNDCLOUD = "https://soundcloud.com/oembed";
    static final String SPOTIFY = "https://open.spotify.com/oembed";
    static final String YOUTUBE = "https://www.youtube.com/oembed";

    private final OEmbedProperties config;
    private final RestClient http;

    @Autowired
    public OEmbedClient(OEmbedProperties config) {
        this(config, RestClient.builder().requestFactory(timeouts()));
    }

    /** Tests pass a builder bound to a mock server. */
    OEmbedClient(OEmbedProperties config, RestClient.Builder builder) {
        this.config = config == null ? new OEmbedProperties(true) : config;
        this.http = builder.build();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(3));
        f.setReadTimeout(Duration.ofSeconds(4));
        return f;
    }

    @Override
    public Optional<VideoMetadata> fetch(String url) {
        String endpoint = endpointFor(url);
        if (endpoint == null || !config.enabled()) {
            return Optional.empty();
        }
        try {
            Response body = http.get()
                    .uri(endpoint + "?format=json&url={url}", url)
                    .retrieve()
                    .body(Response.class);
            if (body == null || (body.title() == null && body.thumbnailUrl() == null)) {
                return Optional.empty();
            }
            return Optional.of(new VideoMetadata(blankToNull(body.title()), blankToNull(body.authorName()), null,
                    blankToNull(body.thumbnailUrl())));
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("oEmbed preview failed for {}: {}", url, e.getMessage());
            return Optional.empty();
        }
    }

    /** The oEmbed endpoint for a link's site, or null when we don't ask that site. */
    static String endpointFor(String url) {
        String host;
        try {
            host = URI.create(url).getHost();
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
        if (host == null) {
            return null;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.equals("soundcloud.com") || host.endsWith(".soundcloud.com")) {
            return SOUNDCLOUD;
        }
        if (host.equals("open.spotify.com") || host.equals("spotify.link")) {
            return SPOTIFY;
        }
        if (host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtu.be")) {
            return YOUTUBE;
        }
        return null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(String title, @JsonProperty("author_name") String authorName,
                    @JsonProperty("thumbnail_url") String thumbnailUrl) {
    }
}
