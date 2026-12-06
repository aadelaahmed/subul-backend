package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.Source;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoLinkParser;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.domain.catalog.VideoRef;

class VideoServiceTest {

    static final String ID = "dQw4w9WgXcQ";
    static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    final VideoRepository videos = mock(VideoRepository.class);
    final SourceRepository sources = mock(SourceRepository.class);
    final VideoMetadataClient youtube = mock(VideoMetadataClient.class);
    final VideoService service =
            new VideoService(videos, sources, youtube, Clock.fixed(NOW, ZoneOffset.UTC), new VideoSettings(List.of()));

    static Video row(OffsetDateTime fetchedAt) {
        return new Video(1, "youtube", ID, "https://www.youtube.com/watch?v=" + ID, "T", "C", 600, null, null, fetchedAt);
    }

    @Test
    void newYouTubeVideoFetchesMetadataOnce() {
        VideoMetadata meta = new VideoMetadata("T", "C", 600, "t.jpg");
        when(videos.findByRef("youtube", ID)).thenReturn(Optional.empty());
        when(youtube.fetch(ID)).thenReturn(Optional.of(meta));
        when(videos.upsert(any(), any(), any(), any())).thenReturn(row(NOW.atOffset(ZoneOffset.UTC)));

        assertThat(service.resolve("https://youtu.be/" + ID + "?si=x", null).id()).isEqualTo(1);

        verify(youtube).fetch(ID);
        verify(videos).upsert(eq(new VideoRef("youtube", ID, "https://www.youtube.com/watch?v=" + ID, null)),
                eq(meta), isNull(), eq(NOW.atOffset(ZoneOffset.UTC)));
    }

    @Test
    void knownVideoWithMetadataCostsNoQuota() {
        Video known = row(NOW.atOffset(ZoneOffset.UTC).minusDays(3));
        when(videos.findByRef("youtube", ID)).thenReturn(Optional.of(known));

        assertThat(service.resolve("https://www.youtube.com/watch?v=" + ID, null)).isSameAs(known);

        verify(youtube, never()).fetch(anyString());
        verify(videos, never()).upsert(any(), any(), any(), any());
    }

    @Test
    void knownVideoWithoutMetadataTriesAgain() {
        when(videos.findByRef("youtube", ID)).thenReturn(Optional.of(row(null)));
        when(youtube.fetch(ID)).thenReturn(Optional.of(new VideoMetadata("T", "C", 600, null)));
        when(videos.upsert(any(), any(), any(), any())).thenReturn(row(NOW.atOffset(ZoneOffset.UTC)));

        service.resolve("https://youtu.be/" + ID, null);

        verify(youtube).fetch(ID);
        verify(videos).upsert(any(), any(), isNull(), any());
    }

    @Test
    void otherSitesNeverCallYouTube() {
        when(videos.findByRef(eq("other"), anyString())).thenReturn(Optional.empty());
        when(videos.upsert(any(), isNull(), isNull(), any())).thenReturn(row(null));

        service.resolve("https://soundcloud.com/show/episode-1", null);

        verify(youtube, never()).fetch(anyString());
    }

    @Test
    void givingASourceUpdatesAKnownVideo() {
        when(sources.findById(5)).thenReturn(Optional.of(new Source(5, "S", null, null, null)));
        when(videos.findByRef("youtube", ID)).thenReturn(Optional.of(row(NOW.atOffset(ZoneOffset.UTC))));
        when(videos.upsert(any(), any(), eq(5L), any())).thenReturn(row(NOW.atOffset(ZoneOffset.UTC)));

        service.resolve("https://youtu.be/" + ID, 5L);

        verify(videos).upsert(any(), isNull(), eq(5L), any());
    }

    @Test
    void unknownSourceIsABadRequest() {
        when(sources.findById(99)).thenReturn(Optional.empty());
        assertDomainError(() -> service.resolve("https://youtu.be/" + ID, 99L), Reason.INVALID);
    }

    @Test
    void notALinkIsABadRequest() {
        assertDomainError(() -> service.resolve("hello", null), Reason.INVALID);
        assertDomainError(() -> service.resolve("ftp://x.com/a", null), Reason.INVALID);
    }

    @Test
    void unknownVideoIdIsNotFound() {
        when(videos.findById(42)).thenReturn(Optional.empty());
        assertDomainError(() -> service.get(42), Reason.NOT_FOUND);
    }

    // ---------- Allowed sites (audit P1-5, app.videos.allowed-hosts) ----------

    VideoService allowing(String... hosts) {
        return new VideoService(videos, sources, youtube, Clock.fixed(NOW, ZoneOffset.UTC),
                new VideoSettings(List.of(hosts)));
    }

    static VideoRef ref(String link) {
        return VideoLinkParser.parse(link).orElseThrow();
    }

    @Test
    void withNoListEverySiteIsAccepted() {
        service.requireAllowedHost(ref("https://tiktok.com/@u/video/7"));
        service.requireAllowedHost(ref("https://example.com/talk.mp4"));
    }

    @Test
    void youTubeCoversEveryYouTubeForm() {
        VideoService onlyYouTube = allowing(" YouTube.com ");
        onlyYouTube.requireAllowedHost(ref("https://youtu.be/" + ID));
        onlyYouTube.requireAllowedHost(ref("https://m.youtube.com/watch?v=" + ID));
        onlyYouTube.requireAllowedHost(ref("https://www.youtube.com/shorts/" + ID));
    }

    @Test
    void aSiteCoversItsSubdomainsButNotLookalikes() {
        VideoService vimeo = allowing("www.vimeo.com");
        vimeo.requireAllowedHost(ref("https://vimeo.com/123"));
        vimeo.requireAllowedHost(ref("https://player.vimeo.com/video/123"));
        assertDomainError(() -> vimeo.requireAllowedHost(ref("https://notvimeo.com/123")), Reason.INVALID);
    }

    @Test
    void otherSitesAreRefusedOnTheUrlField() {
        var e = assertDomainError(() -> allowing("youtube.com").requireAllowedHost(ref("https://tiktok.com/@u/video/7")),
                Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
        assertThat(e.getMessage()).contains("tiktok.com").contains("youtube.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://youtu.be/dQw4w9WgXcQ",
            "https://www.facebook.com/watch/?v=42",
            "https://web.facebook.com/SomePage/videos/123",
            "https://fb.watch/abcDEF/",
            "https://www.instagram.com/reel/Cabc123/",
            "https://www.tiktok.com/@u/video/7123",
            "https://vm.tiktok.com/ZMabc/",
            "https://soundcloud.com/show/episode-1",
            "https://on.soundcloud.com/AbC12",
            "https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk?si=abc",
            "https://spotify.link/AbC12"})
    void theLaunchSitesAcceptEveryFormOfTheirLinks(String link) {
        launchSites().requireAllowedHost(ref(link));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://vimeo.com/1", "https://x.com/u/status/1", "https://example.com/talk.mp4",
            "https://notfacebook.com/watch?v=1", "https://fb.watch.evil.com/a", "https://spotify.link.evil.com/a"})
    void theLaunchSitesRefuseEverythingElse(String link) {
        var e = assertDomainError(() -> launchSites().requireAllowedHost(ref(link)), Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
    }

    @Test
    void aStarAcceptsEverySite() {
        allowing("youtube.com", "*").requireAllowedHost(ref("https://vimeo.com/1"));
    }

    private VideoService launchSites() {
        return allowing("youtube.com", "facebook.com", "instagram.com", "tiktok.com", "soundcloud.com", "spotify.com");
    }

    @Test
    void resolveChecksTheSiteBeforeTouchingTheDatabase() {
        assertDomainError(() -> allowing("youtube.com").resolve("https://vimeo.com/1", null), Reason.INVALID);
        org.mockito.Mockito.verifyNoInteractions(videos, youtube);
    }
}
