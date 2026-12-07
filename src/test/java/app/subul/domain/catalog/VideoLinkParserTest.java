package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class VideoLinkParserTest {

    static final String ID = "dQw4w9WgXcQ";

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/watch?v=" + ID,
            "youtube.com/watch?v=" + ID + "&t=90",
            "https://m.youtube.com/watch?v=" + ID + "&feature=share",
            "https://youtu.be/" + ID + "?si=abc&t=1m30s",
            "https://www.youtube.com/shorts/" + ID,
            "https://youtube.com/live/" + ID + "?si=x",
            "https://www.youtube.com/embed/" + ID,
            "https://www.youtube-nocookie.com/embed/" + ID,
            "https://music.youtube.com/watch?v=" + ID + "&list=PL1",
            "HTTPS://WWW.YOUTUBE.COM/watch?v=" + ID,
            "  https://youtu.be/" + ID + "  ",
            "https://www.youtube.com/watch?list=PL1&v=" + ID})
    void everyYouTubeFormGivesTheSameKey(String link) {
        assertThat(VideoLinkParser.parse(link)).hasValueSatisfying(ref -> {
            assertThat(ref.key()).isEqualTo("youtube:" + ID);
            assertThat(ref.canonicalUrl()).isEqualTo("https://www.youtube.com/watch?v=" + ID);
        });
    }

    @ParameterizedTest
    @CsvSource({
            "https://youtu.be/" + ID + "?t=1m30s, 90",
            "https://youtube.com/watch?v=" + ID + "&t=2040s, 2040",
            "https://youtube.com/watch?v=" + ID + "&t=1h2m3s, 3723",
            "https://youtube.com/watch?v=" + ID + "#t=45, 45",
            // As people type times (audit P2-8), raw or %-encoded.
            "https://youtu.be/" + ID + "?t=1:30, 90",
            "https://youtu.be/" + ID + "?t=1%3A02%3A03, 3723",
            "https://vimeo.com/123456#t=2m, 120"})
    void readsStartTimeFromLink(String link, int expected) {
        assertThat(VideoLinkParser.parse(link).orElseThrow().startSec()).isEqualTo(expected);
    }

    @Test
    void noOrBadStartTimeIsNull() {
        assertThat(VideoLinkParser.parse("https://youtube.com/watch?v=" + ID).orElseThrow().startSec()).isNull();
        assertThat(VideoLinkParser.parse("https://youtube.com/watch?v=" + ID + "&t=abc").orElseThrow().startSec()).isNull();
    }

    @Test
    void otherSitesAreNormalized() {
        assertThat(VideoLinkParser.parse("https://www.example.com/a/b/?utm_source=x&id=5&si=1#frag").orElseThrow().key())
                .isEqualTo("other:https://example.com/a/b?id=5");
        assertThat(VideoLinkParser.parse("https://soundcloud.com/x/y/").orElseThrow().key())
                .isEqualTo("other:https://soundcloud.com/x/y");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @CsvSource({
            "https://youtu.be/" + ID + ", youtube.com",
            "https://m.youtube.com/watch?v=" + ID + ", youtube.com",
            "https://www.youtube-nocookie.com/embed/" + ID + ", youtube.com",
            "https://music.youtube.com/watch?v=" + ID + ", music.youtube.com",
            "https://m.soundcloud.com/x/y, soundcloud.com",
            "https://on.soundcloud.com/AbC, on.soundcloud.com",
            "https://open.spotify.com/episode/x, open.spotify.com",
            "https://fb.com/watch?v=1, facebook.com",
            "https://www.example.com/a, example.com"})
    void keepsTheSiteForTheAcceptedSitesRule(String link, String host) {
        assertThat(VideoLinkParser.parse(link).orElseThrow().host()).isEqualTo(host);
    }

    @Test
    void invalidYouTubeIdFallsBackToOther() {
        assertThat(VideoLinkParser.parse("https://youtube.com/watch?v=short").orElseThrow().platform())
                .isEqualTo(VideoRef.OTHER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "ftp://x.com/a", "not a url at all", "javascript:alert(1)",
            "hello", "https://hello", "http://localhost:8080/watch", "youtube"})
    void rejectsNonHttpInput(String input) {
        assertThat(VideoLinkParser.parse(input)).isEmpty();
    }

    // ---------- Duplicate links on other sites (audit P2-10) ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "https://twitter.com/user/status/123?s=20&t=abc | https://x.com/user/status/123",
            "https://mobile.twitter.com/user/status/123 | https://x.com/user/status/123",
            "https://x.com/user/status/123?ref_src=twsrc | https://x.com/user/status/123",
            "https://www.instagram.com/reel/Cabc123/?igsh=xyz&utm_source=ig_web | https://instagram.com/reel/Cabc123",
            "https://www.instagram.com/reel/Cabc123/?igshid=abc | https://instagram.com/reel/Cabc123",
            "https://www.tiktok.com/@u/video/7123?_r=1&_t=8abc&is_from_webapp=1&sender_device=pc | https://tiktok.com/@u/video/7123",
            "https://m.facebook.com/watch/?v=42&mibextid=x | https://facebook.com/watch?v=42",
            "https://example.com/v?b=2&a=1 | https://example.com/v?a=1&b=2",
            // Facebook, Instagram and TikTok forms (audit P1-5: the sites accepted at launch)
            "https://web.facebook.com/watch/?v=42&rdid=Ab1&__tn__=x | https://facebook.com/watch?v=42",
            "https://fb.com/watch?v=42 | https://facebook.com/watch?v=42",
            "https://mbasic.facebook.com/reel/9876 | https://facebook.com/reel/9876",
            "https://www.facebook.com/SomePage/videos/123456/?ref=share | https://facebook.com/SomePage/videos/123456",
            "https://www.instagram.com/reels/Cabc123/ | https://instagram.com/reel/Cabc123",
            "https://www.instagram.com/some.user/reel/Cabc123/?igsh=1 | https://instagram.com/reel/Cabc123",
            "https://instagr.am/p/Cabc123 | https://instagram.com/p/Cabc123",
            "https://www.instagram.com/some.user/p/Cabc123/ | https://instagram.com/p/Cabc123",
            "https://m.tiktok.com/@u/video/7123?refer=embed | https://tiktok.com/@u/video/7123",
            "https://m.soundcloud.com/show/episode-1?utm_source=clipboard | https://soundcloud.com/show/episode-1",
            "https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk?si=a1b2 | https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk",
            "https://open.spotify.com/intl-ar/episode/4rOoJ6Egrf8K2IrywzwOMk | https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk"})
    void shareFormsOfTheSameLinkGetOneKey(String link, String expected) {
        assertThat(VideoLinkParser.parse(link).orElseThrow().key()).isEqualTo("other:" + expected);
    }

    @Test
    void siteSpecificParamsAreKeptElsewhere() {
        // "s" is a share marker on x.com but may select content on other sites.
        assertThat(VideoLinkParser.parse("https://example.com/watch?s=3").orElseThrow().key())
                .isEqualTo("other:https://example.com/watch?s=3");
    }

    @Test
    void instagramProfilesAndOtherPagesAreLeftAlone() {
        assertThat(VideoLinkParser.parse("https://instagram.com/some.user").orElseThrow().key())
                .isEqualTo("other:https://instagram.com/some.user");
        assertThat(VideoLinkParser.parse("https://instagram.com/explore/tags/x").orElseThrow().key())
                .isEqualTo("other:https://instagram.com/explore/tags/x");
    }

    @Test
    void aYouTubeClipLinkIsKeptAsAnOtherLink() {
        // youtube.com/clip/... ids are not video ids; we cannot map them without the API.
        assertThat(VideoLinkParser.parse("https://youtube.com/clip/UgkxAbc?si=1").orElseThrow().key())
                .isEqualTo("other:https://youtube.com/clip/UgkxAbc");
    }
}
