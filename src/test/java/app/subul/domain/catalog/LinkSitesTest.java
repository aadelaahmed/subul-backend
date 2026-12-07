package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import app.subul.domain.catalog.LinkSites.Kind;

/** Which sites are video, which are audio, and the short names the app shows a logo for. */
class LinkSitesTest {

    static final LinkSites LAUNCH = new LinkSites(List.of("youtube.com", "facebook.com", "instagram.com", "tiktok.com"),
            List.of("soundcloud.com", "spotify.com", "music.youtube.com"));

    @ParameterizedTest
    @CsvSource({
            "youtube.com, VIDEO", "m.youtube.com, VIDEO", "youtu.be, VIDEO", "web.facebook.com, VIDEO",
            "fb.watch, VIDEO", "www.tiktok.com, VIDEO",
            "soundcloud.com, AUDIO", "on.soundcloud.com, AUDIO", "open.spotify.com, AUDIO", "spotify.link, AUDIO",
            // The more specific entry wins: music.youtube.com is audio although youtube.com is video.
            "music.youtube.com, AUDIO"})
    void eachLaunchSiteHasOneKind(String host, Kind kind) {
        assertThat(LAUNCH.kindsOf(host)).containsExactly(kind);
    }

    @Test
    void aSiteInNeitherListIsNotAccepted() {
        assertThat(LAUNCH.kindsOf("vimeo.com")).isEmpty();
        assertThat(LAUNCH.kindsOf("notyoutube.com")).isEmpty();
    }

    @Test
    void aSiteInBothListsCanBeEither() {
        LinkSites both = new LinkSites(List.of("youtube.com", "archive.org"), List.of("archive.org"));
        assertThat(both.kindsOf("archive.org")).isEqualTo(Set.of(Kind.VIDEO, Kind.AUDIO));
    }

    @Test
    void aStarOrAnEmptyListIsAnyOtherSite() {
        LinkSites anyVideo = new LinkSites(List.of("*"), List.of("soundcloud.com"));
        assertThat(anyVideo.kindsOf("vimeo.com")).containsExactly(Kind.VIDEO);
        assertThat(anyVideo.kindsOf("soundcloud.com")).containsExactly(Kind.AUDIO);  // a named site beats "*"
        assertThat(anyVideo.videoHosts()).containsExactly("*");

        LinkSites none = new LinkSites(List.of(), null);
        assertThat(none.kindsOf("example.com")).isEqualTo(Set.of(Kind.VIDEO, Kind.AUDIO));
        assertThat(none.audioHosts()).containsExactly("*");
    }

    @Test
    void entriesAreTidiedAsTyped() {
        LinkSites typed = new LinkSites(List.of(" WWW.YouTube.com ", ""), List.of("SoundCloud.com", "soundcloud.com"));
        assertThat(typed.videoHosts()).containsExactly("youtube.com");
        assertThat(typed.audioHosts()).containsExactly("soundcloud.com");
    }

    @ParameterizedTest
    @CsvSource({
            "youtube, x, VIDEO, youtube",
            "youtube, x, AUDIO, youtube-music",
            "other, https://soundcloud.com/a/b, AUDIO, soundcloud",
            "other, https://open.spotify.com/episode/x, AUDIO, spotify",
            "other, https://podcasts.apple.com/eg/podcast/x, AUDIO, apple-podcasts",
            "other, https://www.anghami.com/episode/1, AUDIO, anghami",
            "other, https://facebook.com/watch?v=1, VIDEO, facebook",
            "other, https://instagram.com/reel/x, VIDEO, instagram",
            "other, https://tiktok.com/@u/video/1, VIDEO, tiktok",
            "other, https://x.com/u/status/1, VIDEO, x",
            "other, https://player.vimeo.com/video/1, VIDEO, vimeo",
            // A site the app has no logo for: its domain, and the app shows a plain icon.
            "other, https://www.example.com/talk.mp3, AUDIO, example.com"})
    void siteNamesForTheLogos(String platform, String url, Kind kind, String name) {
        assertThat(LinkSites.siteName(platform, url, kind)).isEqualTo(name);
    }

    @Test
    void aYouTubeAudioLinkOpensInYouTubeMusic_withoutATime() {
        assertThat(OpenUrls.plain("youtube", "abc", "u", Kind.AUDIO)).isEqualTo("https://music.youtube.com/watch?v=abc");
        assertThat(OpenUrls.forLink("youtube", "abc", "u", 90, Kind.AUDIO)).isEqualTo("https://music.youtube.com/watch?v=abc");
        assertThat(OpenUrls.opensAtStart("youtube", "u", 90, Kind.AUDIO)).isFalse();
        assertThat(OpenUrls.opensAtStart("youtube", "u", 0, Kind.AUDIO)).isTrue();
        // As a video link it is plain YouTube, at the start time.
        assertThat(OpenUrls.forLink("youtube", "abc", "u", 90, Kind.VIDEO)).isEqualTo("https://www.youtube.com/watch?v=abc&t=90s");
        assertThat(OpenUrls.plain("youtube", "abc", "u", Kind.VIDEO)).isEqualTo("https://www.youtube.com/watch?v=abc");
        // Other sites: the same link whichever kind.
        assertThat(OpenUrls.forLink("other", "x", "https://soundcloud.com/a/b", 90, Kind.AUDIO))
                .isEqualTo("https://soundcloud.com/a/b#t=1:30");
    }

    @Test
    void theKindsNameTheirFields() {
        assertThat(Kind.VIDEO.field()).isEqualTo("url");
        assertThat(Kind.AUDIO.field()).isEqualTo("audioUrl");
        assertThat(Kind.AUDIO.value()).isEqualTo("audio");
    }
}
