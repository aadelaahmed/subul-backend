package app.subul.video;

import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import app.subul.common.ApiException;
import app.subul.config.AppProperties;
import app.subul.source.SourceRepository;
import app.subul.video.VideoRepository.VideoRow;

@Service
public class VideoService {

    private final VideoRepository videos;
    private final SourceRepository sources;
    private final YouTubeClient youtube;
    private final Clock clock;
    private final List<String> allowedHosts;

    public VideoService(VideoRepository videos, SourceRepository sources, YouTubeClient youtube, Clock clock,
                        AppProperties props) {
        this.videos = videos;
        this.sources = sources;
        this.youtube = youtube;
        this.clock = clock;
        this.allowedHosts = props.videos() == null ? List.of() : props.videos().allowedHosts().stream()
                .map(h -> h == null ? "" : h.strip().toLowerCase(Locale.ROOT))
                .map(h -> h.startsWith("www.") ? h.substring(4) : h)
                .filter(h -> !h.isEmpty())
                .toList();
    }

    public static VideoRef parseOrReject(String url) {
        return VideoLinkParser.parse(url)
                .orElseThrow(() -> ApiException.badRequest("url", "Not a valid http(s) link: " + url));
    }

    /**
     * Finds or creates the video row for a link. Calls YouTube only for new videos or videos we never
     * got metadata for, so re-using a video costs no API quota.
     */
    public VideoRow resolve(String url, Long sourceId) {
        VideoRef ref = parseOrReject(url);
        requireAllowedHost(ref);
        if (sourceId != null && sources.findById(sourceId).isEmpty()) {
            throw ApiException.badRequest("sourceId", "Unknown source " + sourceId);
        }
        var existing = videos.findByRef(ref.platform(), ref.externalId());
        boolean needsMetadata = existing.map(v -> v.fetchedAt() == null).orElse(true);
        YouTubeClient.Metadata meta = null;
        if (needsMetadata && VideoRef.YOUTUBE.equals(ref.platform())) {
            meta = youtube.fetch(ref.externalId()).orElse(null);
        }
        if (existing.isPresent() && meta == null && sourceId == null) {
            return existing.get();
        }
        return videos.upsert(ref, meta, sourceId, OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC));
    }

    /**
     * Rejects links from sites outside {@code app.videos.allowed-hosts} (400, {@code errors.url}).
     * No list configured: every site is allowed. "youtube.com" covers every YouTube form, youtu.be
     * included; any other entry covers that site and its subdomains.
     */
    public void requireAllowedHost(VideoRef ref) {
        if (allowedHosts.isEmpty()) {
            return;
        }
        String host = VideoRef.YOUTUBE.equals(ref.platform()) ? "youtube.com" : hostOf(ref.canonicalUrl());
        boolean allowed = host != null && allowedHosts.stream()
                .anyMatch(a -> host.equals(a) || host.endsWith("." + a));
        if (!allowed) {
            throw ApiException.badRequest("url", "Links from " + host + " are not accepted. Accepted sites: "
                    + String.join(", ", allowedHosts));
        }
    }

    private static String hostOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public VideoRow get(long id) {
        return videos.findById(id).orElseThrow(() -> ApiException.notFound("Video " + id));
    }
}
