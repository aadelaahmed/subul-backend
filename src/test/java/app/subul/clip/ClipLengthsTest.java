package app.subul.clip;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClipLengthsTest {

    final ClipLengths lengths = new ClipLengths(new ClipLengthProperties(8, 45));

    @Test
    void fromTheSpan_withTheEdgesWhereTheSettingsSayTheyAre() {
        assertThat(lengths.compute(null, 0, 8 * 60 - 1)).isEqualTo("short");
        assertThat(lengths.compute(null, 0, 8 * 60)).isEqualTo("medium");
        assertThat(lengths.compute(null, 60, 45 * 60 + 60)).isEqualTo("medium");  // 45 minutes, included
        assertThat(lengths.compute(null, 0, 45 * 60 + 1)).isEqualTo("long");
    }

    @Test
    void withoutAnEndTimeTheVideosLengthIsUsed() {
        assertThat(lengths.compute(3600, 3300, null)).isEqualTo("short");  // the last 5 minutes
        assertThat(lengths.compute(3600, 0, null)).isEqualTo("long");
        assertThat(lengths.compute(3600, 0, 300)).isEqualTo("short");      // the end time wins
    }

    @Test
    void unknownWithoutAnEndTimeOrALength() {
        assertThat(lengths.compute(null, 0, null, "https://www.facebook.com/watch/?v=1")).isNull();
    }

    @Test
    void shortFormLinksAreShort() {
        assertThat(lengths.compute(null, 0, null, "https://www.youtube.com/shorts/abc")).isEqualTo("short");
        assertThat(lengths.compute(null, 0, null, "https://www.tiktok.com/@a/video/1")).isEqualTo("short");
        assertThat(lengths.compute(null, 0, null, null, "https://www.instagram.com/someone/reel/X/")).isEqualTo("short");
        assertThat(lengths.compute(null, 0, null, "https://www.facebook.com/reel/123")).isEqualTo("short");
        assertThat(lengths.compute(7200, 0, null, "https://www.youtube.com/watch?v=abc")).isEqualTo("long");
    }

    @Test
    void theMinutesAreSettings() {
        ClipLengths wide = new ClipLengths(new ClipLengthProperties(15, 60));
        assertThat(wide.compute(null, 0, 10 * 60)).isEqualTo("short");
        assertThat(wide.compute(null, 0, 50 * 60)).isEqualTo("medium");
    }
}
