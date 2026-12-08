package app.subul.application.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** Pictures for TikTok, Instagram and Facebook links (doc 38): fetched, made small, kept; failures counted. */
class LinkPictureServiceTest {

    final VideoPictureRepository pictures = mock(VideoPictureRepository.class);
    final LinkPictureFetcher fetcher = mock(LinkPictureFetcher.class);
    final PictureCodec codec = mock(PictureCodec.class);
    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-08T18:00:00Z");
    final LinkPictureService service = new LinkPictureService(pictures, fetcher, codec,
            Clock.fixed(Instant.parse("2026-12-08T18:00:00Z"), ZoneOffset.UTC));

    static final byte[] RAW = {1, 2, 3};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8};

    void wanted(VideoPictureRepository.Wanted... links) {
        when(pictures.wanted(LinkPictureService.HOSTS, 3, NOW.minusHours(12), 10)).thenReturn(List.of(links));
    }

    @Test
    void keepsEachPictureAsASmallJpeg() {
        wanted(new VideoPictureRepository.Wanted(4, "https://www.tiktok.com/@a/video/1"));
        when(fetcher.fetch("https://www.tiktok.com/@a/video/1")).thenReturn(new LinkPictureFetcher.Picture(RAW));
        when(codec.toJpeg(RAW, 800)).thenReturn(Optional.of(new PictureCodec.Jpeg(JPEG, 450, 800)));

        assertThat(service.fetchWanted().kept()).isEqualTo(1);

        verify(pictures).save(4, JPEG, 450, 800, NOW);
        verify(pictures, never()).markTried(anyLong(), any());
    }

    @Test
    void noPictureOrAnUnreadableOne_countsATry() {
        wanted(new VideoPictureRepository.Wanted(4, "https://www.instagram.com/reel/x/"),
                new VideoPictureRepository.Wanted(5, "https://www.tiktok.com/@a/video/2"));
        when(fetcher.fetch("https://www.instagram.com/reel/x/")).thenReturn(new LinkPictureFetcher.NoPicture("login required"));
        when(fetcher.fetch("https://www.tiktok.com/@a/video/2")).thenReturn(new LinkPictureFetcher.Picture(RAW));
        when(codec.toJpeg(any(), anyInt())).thenReturn(Optional.empty());

        LinkPictureService.Run run = service.fetchWanted();
        assertThat(run.kept()).isZero();
        assertThat(run.failed()).hasSize(2).first().asString().contains("login required");

        verify(pictures).markTried(4, NOW);
        verify(pictures).markTried(5, NOW);
        verify(pictures, never()).save(anyLong(), any(), anyInt(), anyInt(), any());
    }

    @Test
    void whenYtDlpIsMissing_itStops_andCountsNothing() {
        wanted(new VideoPictureRepository.Wanted(4, "https://www.tiktok.com/@a/video/1"),
                new VideoPictureRepository.Wanted(5, "https://www.tiktok.com/@a/video/2"));
        when(fetcher.fetch(any())).thenReturn(new LinkPictureFetcher.Unavailable("cannot start yt-dlp"));

        assertThat(service.fetchWanted().unavailable()).contains("cannot start yt-dlp");

        verify(fetcher).fetch("https://www.tiktok.com/@a/video/1");
        verify(fetcher, never()).fetch("https://www.tiktok.com/@a/video/2");
        verify(pictures, never()).markTried(anyLong(), any());
    }

    @ParameterizedTest
    @CsvSource({"tiktok.com, true", "www.tiktok.com, true", "vm.tiktok.com, true", "www.instagram.com, true",
            "m.facebook.com, true", "fb.watch, true", "WWW.TIKTOK.COM, true",
            "youtube.com, false", "nottiktok.com, false", "soundcloud.com, false"})
    void whichLinksGetTheirPictureThisWay(String host, boolean wanted) {
        assertThat(LinkPictureService.wants(host)).isEqualTo(wanted);
    }
}
