package app.subul.infrastructure.youtube;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** YouTube sends lengths as ISO-8601 durations. */
class YouTubeDurationsTest {

    @Test
    void youTubeDurations() {
        assertThat(YouTubeDurations.toSeconds("PT1H30M")).isEqualTo(5400);
        assertThat(YouTubeDurations.toSeconds("PT4M13S")).isEqualTo(253);
        assertThat(YouTubeDurations.toSeconds("P1DT2H")).isEqualTo(93600);
        assertThat(YouTubeDurations.toSeconds("P0D")).isNull();  // live streams
        assertThat(YouTubeDurations.toSeconds("garbage")).isNull();
    }
}
