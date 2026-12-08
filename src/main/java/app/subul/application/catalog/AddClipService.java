package app.subul.application.catalog;

import java.util.List;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.LinkSites.Kind;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoRef;

/**
 * An admin adds a clip directly, or edits one: its links are looked up first (each link's row is found or created,
 * with its YouTube metadata), then the clip is written.
 * <p>
 * Deliberately NOT {@code @Transactional}, and a bean of its own: the YouTube call in {@link VideoService#resolve}
 * happens first, outside any database transaction, and the clip is then written by
 * {@link ClipService#create} or {@link ClipService#update}, whose {@code @Transactional} applies because they are
 * called through another bean. (A method calling its own class's {@code @Transactional} method gets no
 * transaction: Spring's proxy is bypassed.)
 */
@Service
public class AddClipService {

    private final VideoService videos;
    private final ClipService clips;

    public AddClipService(VideoService videos, ClipService clips) {
        this.videos = videos;
        this.clips = clips;
    }

    /**
     * What the admin sends. The video link is {@code url} (a link) or {@code videoId} (a video we already have), not
     * both; the audio link is {@code audioUrl}; at least one link. {@code startSec} defaults to the time in the link
     * ({@code ?t=75}: the video link's, else the audio link's), else 0; {@code published} to true; {@code length}
     * null = computed; {@code useVideoPicture} («استخدم صورة الفيديو») to true.
     */
    public record NewClip(String url, String audioUrl, Long videoId, Long sourceId, Integer startSec, Integer endSec,
                          String title, String summary, String length, Boolean published, List<Long> babIds,
                          Boolean useVideoPicture) {

        /** A clip that shows its link's picture. */
        public NewClip(String url, String audioUrl, Long videoId, Long sourceId, Integer startSec, Integer endSec,
                       String title, String summary, String length, Boolean published, List<Long> babIds) {
            this(url, audioUrl, videoId, sourceId, startSec, endSec, title, summary, length, published, babIds, null);
        }
    }

    public ClipService.AdminClip add(NewClip n, long createdBy) {
        // Checked first: an unknown value or a refused link must not leave a new video row behind.
        String length = ClipLength.parse(n.length(), "length");
        String url = blankToNull(n.url());
        String audioUrl = blankToNull(n.audioUrl());
        if (url != null && n.videoId() != null) {
            throw DomainException.invalid("url", "Give url or videoId, not both");
        }
        if (url == null && n.videoId() == null && audioUrl == null) {
            throw DomainException.invalid("url", "Give a video link (url or videoId) or an audio link (audioUrl)");
        }
        VideoRef videoRef = url == null ? null : checked(url, Kind.VIDEO);
        VideoRef audioRef = audioUrl == null ? null : checked(audioUrl, Kind.AUDIO);

        Video video = url != null ? videos.resolve(url, n.sourceId(), Kind.VIDEO)
                : n.videoId() != null ? videos.get(n.videoId()) : null;
        Video audio = audioUrl == null ? null : videos.resolve(audioUrl, n.sourceId(), Kind.AUDIO);
        // Like suggestions: a time written in the link is the start unless startSec is given.
        Integer startInLink = videoRef != null && videoRef.startSec() != null ? videoRef.startSec()
                : audioRef != null ? audioRef.startSec() : null;
        int start = n.startSec() != null ? n.startSec() : (startInLink != null ? startInLink : 0);
        boolean published = n.published() == null || n.published();
        return clips.create(new ClipService.Links(video, audio),
                new ClipService.ClipFields(start, n.endSec(), n.title(), n.summary(), length, published, n.babIds(),
                        n.useVideoPicture()),
                createdBy, url, audioUrl);
    }

    /**
     * An edit. For each link, {@code url} and {@code audioUrl}: null keeps the clip's link, blank removes it, a link
     * replaces it. At least one link must remain.
     */
    public record EditedClip(String url, String audioUrl, ClipService.ClipFields fields) {
    }

    public ClipService.AdminClip edit(long id, EditedClip e) {
        ClipService.Links current = clips.links(id);  // 404 for an unknown clip
        // Every new link is checked before any row is created.
        if (e.url() != null && !e.url().isBlank()) {
            checked(e.url(), Kind.VIDEO);
        }
        if (e.audioUrl() != null && !e.audioUrl().isBlank()) {
            checked(e.audioUrl(), Kind.AUDIO);
        }
        Video video = e.url() == null ? current.video() : resolveOrNone(e.url(), Kind.VIDEO);
        Video audio = e.audioUrl() == null ? current.audio() : resolveOrNone(e.audioUrl(), Kind.AUDIO);
        if (video == null && audio == null) {
            throw DomainException.invalid("url", "A clip needs a video link or an audio link");
        }
        return clips.update(id, new ClipService.Links(video, audio), e.fields());
    }

    private Video resolveOrNone(String url, Kind kind) {
        return url.isBlank() ? null : videos.resolve(url, null, kind);
    }

    /** Parses the link (400 on url or audioUrl) and checks its site is accepted for this kind. Creates nothing. */
    private VideoRef checked(String url, Kind kind) {
        VideoRef ref = VideoService.parseOrReject(url, kind.field());
        videos.requireAllowed(ref, kind);
        return ref;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
