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
import app.subul.domain.catalog.LinkSites.Kind;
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
    final LinkPreviewClient previews = mock(LinkPreviewClient.class);
    final VideoService service =
            new VideoService(videos, sources, youtube, previews, Clock.fixed(NOW, ZoneOffset.UTC), new VideoSettings(List.of(), List.of()));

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
        verify(videos).upsert(eq(new VideoRef("youtube", ID, "https://www.youtube.com/watch?v=" + ID, null, "youtube.com")),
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
    void aNewSoundCloudLinkGetsItsPictureFromThePreview_once() {
        VideoMetadata artwork = new VideoMetadata("حلقة 12 by بودكاست وعي", "بودكاست وعي", null, "https://i1.sndcdn.com/a.jpg");
        String clean = "https://soundcloud.com/show/episode-1";
        when(videos.findByRef("other", clean)).thenReturn(Optional.empty());
        when(previews.fetch(clean)).thenReturn(Optional.of(artwork));
        when(videos.upsert(any(), any(), any(), any())).thenReturn(row(NOW.atOffset(ZoneOffset.UTC)));

        service.resolve(clean + "?utm_source=clipboard", null, Kind.AUDIO);

        verify(previews).fetch(clean);  // the clean link, without tracking
        verify(videos).upsert(any(), eq(artwork), isNull(), eq(NOW.atOffset(ZoneOffset.UTC)));
        verify(youtube, never()).fetch(anyString());
    }

    @Test
    void aKnownLinkWithItsPictureIsNotLookedUpAgain_andYouTubeUsesThePreviewOnlyWhenItsApiGivesNothing() {
        Video known = new Video(2, "other", "https://soundcloud.com/a/b", "https://soundcloud.com/a/b", "T", null, null,
                "https://i1.sndcdn.com/a.jpg", null, NOW.atOffset(ZoneOffset.UTC));
        when(videos.findByRef("other", "https://soundcloud.com/a/b")).thenReturn(Optional.of(known));
        assertThat(service.resolve("https://soundcloud.com/a/b", null, Kind.AUDIO)).isSameAs(known);

        when(videos.findByRef("youtube", ID)).thenReturn(Optional.empty());
        when(videos.upsert(any(), any(), any(), any())).thenReturn(row(NOW.atOffset(ZoneOffset.UTC)));
        when(youtube.fetch(ID)).thenReturn(Optional.of(new VideoMetadata("T", "C", 600, null)));
        service.resolve("https://youtu.be/" + ID, null);
        verify(previews, never()).fetch(anyString());

        // No API key (or the API failed): YouTube's free preview gives the title (doc 41).
        when(youtube.fetch(ID)).thenReturn(Optional.empty());
        VideoMetadata preview = new VideoMetadata("From the preview", "Channel", null, "https://i.ytimg.com/vi/x/hqdefault.jpg");
        String clean = "https://www.youtube.com/watch?v=" + ID;
        when(previews.fetch(clean)).thenReturn(Optional.of(preview));
        service.resolve("https://youtu.be/" + ID, null);
        verify(previews).fetch(clean);
        verify(videos).upsert(any(), eq(preview), any(), any());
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

    // ---------- Accepted sites (audit P1-5): app.videos.allowed-hosts (video) and app.videos.audio-hosts (audio) ----------

    static final List<String> LAUNCH_AUDIO = List.of("soundcloud.com", "spotify.com", "music.youtube.com");

    VideoService allowing(String... videoHosts) {
        return new VideoService(videos, sources, youtube, previews, Clock.fixed(NOW, ZoneOffset.UTC),
                new VideoSettings(List.of(videoHosts), LAUNCH_AUDIO));
    }

    static VideoRef ref(String link) {
        return VideoLinkParser.parse(link).orElseThrow();
    }

    @Test
    void withNoListsEverySiteIsAcceptedAsEither() {
        service.requireAllowed(ref("https://tiktok.com/@u/video/7"), Kind.VIDEO);
        service.requireAllowed(ref("https://example.com/talk.mp4"), Kind.AUDIO);
        service.requireAllowed(ref("https://soundcloud.com/show/ep"), Kind.VIDEO);
    }

    @Test
    void youTubeCoversEveryYouTubeForm() {
        VideoService onlyYouTube = allowing(" YouTube.com ");
        onlyYouTube.requireAllowed(ref("https://youtu.be/" + ID), Kind.VIDEO);
        onlyYouTube.requireAllowed(ref("https://m.youtube.com/watch?v=" + ID), Kind.VIDEO);
        onlyYouTube.requireAllowed(ref("https://www.youtube.com/shorts/" + ID), Kind.VIDEO);
    }

    @Test
    void aSiteCoversItsSubdomainsButNotLookalikes() {
        VideoService vimeo = allowing("www.vimeo.com");
        vimeo.requireAllowed(ref("https://vimeo.com/123"), Kind.VIDEO);
        vimeo.requireAllowed(ref("https://player.vimeo.com/video/123"), Kind.VIDEO);
        assertDomainError(() -> vimeo.requireAllowed(ref("https://notvimeo.com/123"), Kind.VIDEO), Reason.INVALID);
    }

    @Test
    void otherSitesAreRefusedOnTheirField_namingTheAcceptedSites() {
        var e = assertDomainError(() -> allowing("youtube.com").requireAllowed(ref("https://tiktok.com/@u/video/7"), Kind.VIDEO),
                Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
        assertThat(e.getMessage()).contains("tiktok.com").contains("youtube.com").contains("soundcloud.com");
        var audio = assertDomainError(() -> allowing("youtube.com").requireAllowed(ref("https://tiktok.com/@u/video/7"), Kind.AUDIO),
                Reason.INVALID);
        assertThat(audio.fieldErrors()).containsKey("audioUrl");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://youtu.be/dQw4w9WgXcQ",
            "https://www.facebook.com/watch/?v=42",
            "https://web.facebook.com/SomePage/videos/123",
            "https://fb.watch/abcDEF/",
            "https://www.instagram.com/reel/Cabc123/",
            "https://www.tiktok.com/@u/video/7123",
            "https://vm.tiktok.com/ZMabc/"})
    void theLaunchVideoSitesAcceptEveryFormOfTheirLinks_asVideoOnly(String link) {
        launchSites().requireAllowed(ref(link), Kind.VIDEO);
        var e = assertDomainError(() -> launchSites().requireAllowed(ref(link), Kind.AUDIO), Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("audioUrl");
        assertThat(e.getMessage()).contains("video");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://soundcloud.com/show/episode-1",
            "https://m.soundcloud.com/show/episode-1",
            "https://on.soundcloud.com/AbC12",
            "https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk?si=abc",
            "https://spotify.link/AbC12",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1"})
    void theLaunchAudioSitesAreAudioOnly_YouTubeMusicIncluded(String link) {
        launchSites().requireAllowed(ref(link), Kind.AUDIO);
        var e = assertDomainError(() -> launchSites().requireAllowed(ref(link), Kind.VIDEO), Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
        assertThat(e.getMessage()).contains("audio");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://vimeo.com/1", "https://x.com/u/status/1", "https://example.com/talk.mp4",
            "https://notfacebook.com/watch?v=1", "https://fb.watch.evil.com/a", "https://spotify.link.evil.com/a"})
    void theLaunchSitesRefuseEverythingElse(String link) {
        var e = assertDomainError(() -> launchSites().requireAllowed(ref(link), Kind.VIDEO), Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
        assertDomainError(() -> launchSites().requireAllowed(ref(link), Kind.AUDIO), Reason.INVALID);
    }

    @Test
    void aStarAcceptsEveryOtherSite_theAudioListStillWins() {
        VideoService any = allowing("youtube.com", "*");
        any.requireAllowed(ref("https://vimeo.com/1"), Kind.VIDEO);
        any.requireAllowed(ref("https://soundcloud.com/a/b"), Kind.AUDIO);
        assertDomainError(() -> any.requireAllowed(ref("https://soundcloud.com/a/b"), Kind.VIDEO), Reason.INVALID);
    }

    private VideoService launchSites() {
        return allowing("youtube.com", "facebook.com", "instagram.com", "tiktok.com");
    }

    @Test
    void resolveChecksTheSiteBeforeTouchingTheDatabase() {
        assertDomainError(() -> allowing("youtube.com").resolve("https://vimeo.com/1", null), Reason.INVALID);
        assertDomainError(() -> allowing("youtube.com").resolve("https://youtu.be/" + ID, null, Kind.AUDIO), Reason.INVALID);
        org.mockito.Mockito.verifyNoInteractions(videos, youtube);
    }

    @Test
    void aYouTubeMusicLinkIsTheSameRowAsTheVideo() {
        Video known = row(NOW.atOffset(ZoneOffset.UTC));
        when(videos.findByRef("youtube", ID)).thenReturn(Optional.of(known));
        assertThat(launchSites().resolve("https://music.youtube.com/watch?v=" + ID, null, Kind.AUDIO)).isSameAs(known);
    }
}
