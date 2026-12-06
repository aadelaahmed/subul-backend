package app.subul.application.catalog;

import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoLinkParser;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.domain.catalog.VideoRef;

/** Videos behind clips: parsing and accepting links, and finding or creating the video with its metadata. */
@Service
public class VideoService {

    /** Short-link domains that belong to a site, so allowing the site allows them too. */
    private static final Map<String, String> SITE_OF = Map.of(
            "youtu.be", "youtube.com",
            "fb.watch", "facebook.com",
            "spotify.link", "spotify.com");

    private final VideoRepository videos;
    private final SourceRepository sources;
    private final VideoMetadataClient youtube;
    private final Clock clock;
    private final List<String> allowedHosts;

    public VideoService(VideoRepository videos, SourceRepository sources, VideoMetadataClient youtube, Clock clock,
                        VideoSettings settings) {
        this.videos = videos;
        this.sources = sources;
        this.youtube = youtube;
        this.clock = clock;
        List<String> hosts = settings.allowedHosts() == null ? List.of() : settings.allowedHosts().stream()
                .map(h -> h == null ? "" : h.strip().toLowerCase(Locale.ROOT))
                .map(h -> h.startsWith("www.") ? h.substring(4) : h)
                .filter(h -> !h.isEmpty())
                .toList();
        this.allowedHosts = hosts.contains("*") ? List.of() : hosts;
    }

    public static VideoRef parseOrReject(String url) {
        return VideoLinkParser.parse(url)
                .orElseThrow(() -> DomainException.invalid("url", "Not a valid http(s) link: " + url));
    }

    /**
     * Finds or creates the video row for a link. Calls YouTube only for new videos or videos we never
     * got metadata for, so re-using a video costs no API quota.
     */
    public Video resolve(String url, Long sourceId) {
        VideoRef ref = parseOrReject(url);
        requireAllowedHost(ref);
        if (sourceId != null && sources.findById(sourceId).isEmpty()) {
            throw DomainException.invalid("sourceId", "Unknown source " + sourceId);
        }
        var existing = videos.findByRef(ref.platform(), ref.externalId());
        boolean needsMetadata = existing.map(v -> v.fetchedAt() == null).orElse(true);
        VideoMetadata meta = null;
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
     * No list (or "*"): every site is allowed. "youtube.com" covers every YouTube form, youtu.be
     * included; "facebook.com" covers fb.watch; any entry covers that site and its subdomains.
     */
    public void requireAllowedHost(VideoRef ref) {
        if (allowedHosts.isEmpty()) {
            return;
        }
        String rawHost = VideoRef.YOUTUBE.equals(ref.platform()) ? "youtube.com" : hostOf(ref.canonicalUrl());
        String host = rawHost == null ? null : SITE_OF.getOrDefault(rawHost, rawHost);
        boolean allowed = host != null && allowedHosts.stream()
                .anyMatch(a -> host.equals(a) || host.endsWith("." + a));
        if (!allowed) {
            throw DomainException.invalid("url", "Links from " + rawHost + " are not accepted. Accepted sites: "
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

    public Video get(long id) {
        return videos.findById(id).orElseThrow(() -> DomainException.notFound("Video " + id));
    }
}
