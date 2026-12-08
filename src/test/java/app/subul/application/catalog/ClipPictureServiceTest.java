package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.RankedClip;

/** A clip's own picture (doc 38): kept as the codec made it, refused when unreadable or too large, per clip. */
class ClipPictureServiceTest {

    final ClipRepository clips = mock(ClipRepository.class);
    final ClipPictureRepository pictures = mock(ClipPictureRepository.class);
    final PictureCodec codec = mock(PictureCodec.class);
    final ClipService clipService = mock(ClipService.class);
    final Clock clock = Clock.fixed(Instant.parse("2026-12-08T18:00:00Z"), ZoneOffset.UTC);
    final ClipPictureService service = new ClipPictureService(clips, pictures, codec, clipService, clock);

    static final byte[] UPLOAD = {1, 2, 3};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, 9};

    @BeforeEach
    void aClip() {
        RankedClip clip = new RankedClip(new ClipView(7, "T", null, 0, null, "u", true, "short",
                new ClipView.VideoInfo(3, "tiktok", null, null, null, null), null, List.of()), 1, true, false, 3L, null);
        when(clips.findById(7)).thenReturn(Optional.of(clip));
        when(clips.findById(8)).thenReturn(Optional.empty());
        when(clipService.get(7)).thenReturn(new ClipService.AdminClip(clip.clip(), true, List.of(1L)));
    }

    @Test
    void keepsTheJpegTheCodecMade_noLargerThan800_stampedNow() {
        when(codec.toJpeg(UPLOAD, 800)).thenReturn(Optional.of(new PictureCodec.Jpeg(JPEG, 450, 800)));

        ClipService.AdminClip clip = service.set(7, UPLOAD);

        verify(pictures).save(7, JPEG, 450, 800, OffsetDateTime.parse("2026-12-08T18:00:00Z"));
        assertThat(clip.clip().id()).isEqualTo(7);
    }

    @Test
    void anUnreadableFile_isRefusedOnThePictureField_andNothingIsKept() {
        when(codec.toJpeg(any(), anyInt())).thenReturn(Optional.empty());

        var e = assertDomainError(() -> service.set(7, UPLOAD), Reason.INVALID);

        assertThat(e.fieldErrors()).containsKey("picture");
        verify(pictures, never()).save(anyLong(), any(), anyInt(), anyInt(), any());
    }

    @Test
    void anEmptyOrTooLargeUpload_isRefusedBeforeDecoding() {
        assertThat(assertDomainError(() -> service.set(7, new byte[0]), Reason.INVALID).fieldErrors()).containsKey("picture");
        assertThat(assertDomainError(() -> service.set(7, null), Reason.INVALID).fieldErrors()).containsKey("picture");
        byte[] huge = new byte[ClipPictureService.MAX_UPLOAD_BYTES + 1];
        assertThat(assertDomainError(() -> service.set(7, huge), Reason.INVALID).getMessage()).contains("10 MB");
        verify(codec, never()).toJpeg(any(), anyInt());
    }

    @Test
    void anUnknownClip_is404_forSettingAndRemoving() {
        assertDomainError(() -> service.set(8, UPLOAD), Reason.NOT_FOUND);
        assertDomainError(() -> service.remove(8), Reason.NOT_FOUND);
        verify(codec, never()).toJpeg(any(), anyInt());
        verify(pictures, never()).delete(anyLong());
    }

    @Test
    void removing_takesThePictureAway_evenWhenThereWasNone() {
        when(pictures.delete(7)).thenReturn(false);
        assertThat(service.remove(7).clip().id()).isEqualTo(7);
        verify(pictures).delete(eq(7L));
    }

    @Test
    void servingAClipWithoutAPicture_is404() {
        when(pictures.find(7)).thenReturn(Optional.empty());
        assertDomainError(() -> service.get(7), Reason.NOT_FOUND);
    }
}
