package app.subul.application.catalog;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.LinkSites;
import app.subul.domain.catalog.LinkSites.Kind;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoLinkParser;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.domain.catalog.VideoRef;

/**
 * The outside links behind clips, to watch or to listen to: parsing and accepting them, and finding or creating
 * their row in {@code videos} with its metadata.
 */
@Service
public class VideoService {

    private final VideoRepository videos;
    private final SourceRepository sources;
    private final VideoMetadataClient youtube;
    private final LinkPreviewClient previews;
    private final Clock clock;
    private final LinkSites sites;

    public VideoService(VideoRepository videos, SourceRepository sources, VideoMetadataClient youtube,
                        LinkPreviewClient previews, Clock clock, VideoSettings settings) {
        this.videos = videos;
        this.sources = sources;
        this.youtube = youtube;
        this.previews = previews;
        this.clock = clock;
        this.sites = settings.sites();
    }

    /** The accepted sites for each kind of link, as the server is set up. */
    public LinkSites sites() {
        return sites;
    }

    public static VideoRef parseOrReject(String url) {
        return parseOrReject(url, Kind.VIDEO.field());
    }

    /** @param field where the error goes: url or audioUrl */
    public static VideoRef parseOrReject(String url, String field) {
        return VideoLinkParser.parse(url)
                .orElseThrow(() -> DomainException.invalid(field, "Not a valid http(s) link: " + url));
    }

    /**
     * Parses a link and checks that its site is accepted for this kind of link (400 on {@code url} or
     * {@code audioUrl} otherwise). Touches nothing: call it for every link before creating any row.
     */
    public VideoRef check(String url, Kind kind) {
        VideoRef ref = parseOrReject(url, kind.field());
        requireAllowed(ref, kind);
        return ref;
    }

    /** A video link: see {@link #resolve(String, Long, Kind)}. */
    public Video resolve(String url, Long sourceId) {
        return resolve(url, sourceId, Kind.VIDEO);
    }

    /**
     * Finds or creates the row for a link. Asks the site about it only for new links or links we never got metadata
     * for, so re-using a video costs no API quota: YouTube (title, length, picture; without an API key, or when the API
     * fails, YouTube's free preview: title and picture, no length), or the free preview of other sites (SoundCloud and
     * Spotify: title and picture, so an audio-only clip shows its artwork; TikTok, Instagram, Facebook: title through
     * yt-dlp, doc 41). A YouTube Music link is the same row as the YouTube video.
     */
    public Video resolve(String url, Long sourceId, Kind kind) {
        VideoRef ref = check(url, kind);
        if (sourceId != null && sources.findById(sourceId).isEmpty()) {
            throw DomainException.invalid("sourceId", "Unknown source " + sourceId);
        }
        var existing = videos.findByRef(ref.platform(), ref.externalId());
        boolean needsMetadata = existing.map(v -> v.fetchedAt() == null).orElse(true);
        VideoMetadata meta = null;
        if (needsMetadata) {
            meta = VideoRef.YOUTUBE.equals(ref.platform())
                    ? youtube.fetch(ref.externalId()).or(() -> previews.fetch(ref.canonicalUrl())).orElse(null)
                    : previews.fetch(ref.canonicalUrl()).orElse(null);
        }
        if (existing.isPresent() && meta == null && sourceId == null) {
            return existing.get();
        }
        return videos.upsert(ref, meta, sourceId, OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC));
    }

    /**
     * Rejects a link whose site is not accepted for this kind (400 on {@code url} for a video link, on
     * {@code audioUrl} for an audio one): a site in neither list, or an audio site in the video field and the other
     * way round, so the person knows which field it belongs in.
     */
    public void requireAllowed(VideoRef ref, Kind kind) {
        Set<Kind> kinds = sites.kindsOf(ref.host());
        if (kinds.contains(kind)) {
            return;
        }
        String site = LinkSites.siteOf(ref.host());
        if (kinds.isEmpty()) {
            throw DomainException.invalid(kind.field(), "Links from " + site + " are not accepted. Video sites: "
                    + String.join(", ", sites.videoHosts()) + "; audio sites: " + String.join(", ", sites.audioHosts()));
        }
        throw DomainException.invalid(kind.field(), kind == Kind.VIDEO
                ? "Links from " + site + " are audio: send it as audioUrl"
                : "Links from " + site + " are video: send it as url");
    }

    /**
     * The picture of each link we know, by key ({@code platform:externalId}): as clips show it (YouTube's, a site's
     * artwork, or the copy kept here). A YouTube link we have no row for still gets YouTube's standard picture. No
     * network call. Keys with no picture are left out.
     */
    public java.util.Map<String, String> picturesByKey(java.util.Collection<String> keys) {
        java.util.Map<String, String> pictures = new java.util.HashMap<>();
        if (keys == null || keys.isEmpty()) {
            return pictures;
        }
        for (Video v : videos.findByKeys(keys)) {
            if (v.thumbnailUrl() != null) {
                pictures.put(v.platform() + ":" + v.externalId(), v.thumbnailUrl());
            }
        }
        for (String key : keys) {
            if (!pictures.containsKey(key) && key.startsWith(VideoRef.YOUTUBE + ":")) {
                String picture = app.subul.domain.catalog.Thumbnails.forVideo(VideoRef.YOUTUBE,
                        key.substring(VideoRef.YOUTUBE.length() + 1), null);
                if (picture != null) {
                    pictures.put(key, picture);
                }
            }
        }
        return pictures;
    }

    public Video get(long id) {
        return videos.findById(id).orElseThrow(() -> DomainException.notFound("Video " + id));
    }
}
