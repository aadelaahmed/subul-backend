package app.subul.clip;

import static app.subul.TestFixtures.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class ClipLengthTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://youtube.com/shorts/dQw4w9WgXcQ?si=abc",
            "m.youtube.com/shorts/dQw4w9WgXcQ",
            "HTTPS://WWW.YOUTUBE.COM/SHORTS/dQw4w9WgXcQ",
            "https://www.tiktok.com/@someone/video/7300000000000000000",
            "https://vm.tiktok.com/ZMabc123/",
            "https://www.instagram.com/reel/C1abc/",
            "https://instagram.com/someone/reels/C1abc",
            "https://instagr.am/reel/C1abc",
            "https://www.facebook.com/reel/1234567890"})
    void shortFormLinksAreShort(String url) {
        assertThat(ClipLength.isShortFormLink(url)).isTrue();
        assertThat(ClipLength.guess(url, 0, null, 3600)).isEqualTo(ClipLength.SHORT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?t=90",
            "https://notyoutube.com/shorts/x",
            "https://www.instagram.com/p/C1abc/",
            "https://www.facebook.com/watch/?v=123",
            "https://example.com/?next=youtube.com/shortsx"})
    void otherLinksAreNotShortForm(String url) {
        assertThat(ClipLength.isShortFormLink(url)).isFalse();
    }

    @Test
    void threeMinutesOrLessIsShort() {
        String url = "https://youtu.be/dQw4w9WgXcQ";
        assertThat(ClipLength.guess(url, 100, 280, null)).isEqualTo(ClipLength.SHORT);  // exactly 180 s
        assertThat(ClipLength.guess(url, 100, 281, null)).isEqualTo(ClipLength.LONG);
        assertThat(ClipLength.guess(url, null, 60, null)).isEqualTo(ClipLength.SHORT);  // no start = from 0
    }

    @Test
    void withoutAnEndTheVideoLengthDecides() {
        String url = "https://youtu.be/dQw4w9WgXcQ";
        assertThat(ClipLength.guess(url, 0, null, 150)).isEqualTo(ClipLength.SHORT);
        assertThat(ClipLength.guess(url, 0, null, 3600)).isEqualTo(ClipLength.LONG);
        assertThat(ClipLength.guess(url, 3500, null, 3600)).isEqualTo(ClipLength.SHORT);  // the last 100 s
        assertThat(ClipLength.guess(url, 0, null, null)).isEqualTo(ClipLength.LONG);  // unknown counts as long
        assertThat(ClipLength.guess(null, 0, null, null)).isEqualTo(ClipLength.LONG);
    }

    @Test
    void parseAcceptsOnlyShortOrLong() {
        assertThat(ClipLength.parse(null, "length")).isNull();
        assertThat(ClipLength.parse(" short ", "length")).isEqualTo("short");
        assertThat(ClipLength.parse("long", "length")).isEqualTo("long");
        assertApiError(() -> ClipLength.parse("medium", "length"), HttpStatus.BAD_REQUEST);
        assertApiError(() -> ClipLength.parse("SHORT", "length"), HttpStatus.BAD_REQUEST);
        assertApiError(() -> ClipLength.parse("", "length"), HttpStatus.BAD_REQUEST);
    }
}
