package app.subul.infrastructure.linkpreview;

import java.util.Optional;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import app.subul.application.catalog.LinkPreviewClient;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.infrastructure.linkpicture.YtDlpLinkPreviewClient;
import app.subul.infrastructure.oembed.OEmbedClient;

/**
 * The {@link LinkPreviewClient} the application gets (doc 41): the site's free oEmbed preview first (SoundCloud,
 * Spotify, YouTube), then yt-dlp for the sites with none (TikTok, Instagram, Facebook). Each answers only for its own
 * sites, so at most one of them goes over the network for a link.
 */
@Primary
@Component
public class LinkPreviews implements LinkPreviewClient {

    private final OEmbedClient oembed;
    private final YtDlpLinkPreviewClient ytDlp;

    public LinkPreviews(OEmbedClient oembed, YtDlpLinkPreviewClient ytDlp) {
        this.oembed = oembed;
        this.ytDlp = ytDlp;
    }

    @Override
    public Optional<VideoMetadata> fetch(String url) {
        return oembed.fetch(url).or(() -> ytDlp.fetch(url));
    }
}
