package app.subul.application.catalog;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.subul.domain.DomainException;

/**
 * A clip's own picture (NEXT-TASKS N12, doc 38). TikTok, Instagram and Facebook stopped giving a picture for a link
 * (their previews send none since 2025-2026), so an admin can give any clip a picture of its own: a screenshot of the
 * video, for example. Users then see it before the link's picture or Subul's own.
 * <p>
 * The upload is re-encoded here ({@link PictureCodec}): whatever the phone sent, the server keeps and serves only a
 * JPEG it made, at most {@value StoredPicture#MAX_SIDE} px a side, without the photo's metadata.
 */
@Service
public class ClipPictureService {

    /** The largest upload accepted, before it is made smaller. */
    public static final int MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

    private final ClipRepository clips;
    private final ClipPictureRepository pictures;
    private final PictureCodec codec;
    private final ClipService clipService;
    private final Clock clock;

    public ClipPictureService(ClipRepository clips, ClipPictureRepository pictures, PictureCodec codec,
                              ClipService clipService, Clock clock) {
        this.clips = clips;
        this.pictures = pictures;
        this.codec = codec;
        this.clipService = clipService;
        this.clock = clock;
    }

    /** Gives the clip this picture (replacing one it had). 404 for an unknown clip, 400 on {@code picture}. */
    @Transactional
    public ClipService.AdminClip set(long clipId, byte[] image) {
        requireClip(clipId);
        if (image == null || image.length == 0) {
            throw DomainException.invalid("picture", "No picture was sent");
        }
        if (image.length > MAX_UPLOAD_BYTES) {
            throw DomainException.invalid("picture", "The picture is larger than 10 MB");
        }
        PictureCodec.Jpeg jpeg = codec.toJpeg(image, StoredPicture.MAX_SIDE)
                .orElseThrow(() -> DomainException.invalid("picture", "Not a picture we can read: send a JPEG or PNG"));
        pictures.save(clipId, jpeg.bytes(), jpeg.width(), jpeg.height(),
                OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC));
        return clipService.get(clipId);
    }

    /** Takes the clip's own picture away: it shows its link's picture (or Subul's) again. */
    @Transactional
    public ClipService.AdminClip remove(long clipId) {
        requireClip(clipId);
        pictures.delete(clipId);
        return clipService.get(clipId);
    }

    /** The picture to serve. 404 when the clip has none (or does not exist). */
    @Transactional(readOnly = true)
    public StoredPicture get(long clipId) {
        return pictures.find(clipId).orElseThrow(() -> DomainException.notFound("Picture of clip " + clipId));
    }

    private void requireClip(long clipId) {
        if (clips.findById(clipId).isEmpty()) {
            throw DomainException.notFound("Clip " + clipId);
        }
    }
}
