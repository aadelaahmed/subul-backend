package app.subul.application.catalog;

import java.util.List;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.ClipLength;
import app.subul.domain.catalog.Video;

/**
 * An admin adds a clip directly: from a link (the video is found or created, with its YouTube metadata) or from a
 * video we already have.
 * <p>
 * Deliberately NOT {@code @Transactional}, and a bean of its own: the YouTube call in {@link VideoService#resolve}
 * happens first, outside any database transaction, and the clip is then written by
 * {@link ClipService#create}, whose {@code @Transactional} applies because it is called through another bean. (A
 * method calling its own class's {@code @Transactional} method gets no transaction: Spring's proxy is bypassed.)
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
     * What the admin sends: exactly one of {@code url} or {@code videoId}. {@code startSec} defaults to the time in
     * the link ({@code ?t=75}), else 0; {@code published} to true; {@code length} null = computed.
     */
    public record NewClip(String url, Long videoId, Long sourceId, Integer startSec, Integer endSec, String title,
                          String summary, String length, Boolean published, List<Long> babIds) {
    }

    public ClipService.AdminClip add(NewClip n, long createdBy) {
        // Checked first: an unknown value must not leave a new video row behind.
        String length = ClipLength.parse(n.length(), "length");
        boolean hasUrl = n.url() != null && !n.url().isBlank();
        if (hasUrl == (n.videoId() != null)) {
            throw DomainException.invalid("url", "Give exactly one of url or videoId");
        }
        Video video = hasUrl ? videos.resolve(n.url(), n.sourceId()) : videos.get(n.videoId());
        // Like suggestions: a time written in the link is the start unless startSec is given.
        Integer startInLink = hasUrl ? VideoService.parseOrReject(n.url()).startSec() : null;
        int start = n.startSec() != null ? n.startSec() : (startInLink != null ? startInLink : 0);
        boolean published = n.published() == null || n.published();
        return clips.create(video,
                new ClipService.ClipFields(start, n.endSec(), n.title(), n.summary(), length, published, n.babIds()),
                createdBy, hasUrl ? n.url() : null);
    }
}
