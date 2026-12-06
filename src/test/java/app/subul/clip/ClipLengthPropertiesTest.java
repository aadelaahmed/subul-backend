package app.subul.clip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ClipLengthPropertiesTest {

    @Test
    void missingValuesFallBackTo8And45() {
        ClipLengthProperties none = new ClipLengthProperties(0, 0);
        assertThat(none.shortUnderMinutes()).isEqualTo(8);
        assertThat(none.longOverMinutes()).isEqualTo(45);
        assertThat(new ClipLengthProperties(5, 30)).isEqualTo(new ClipLengthProperties(5, 30));
    }

    @Test
    void longMustNotStartBeforeShortEnds() {
        assertThat(new ClipLengthProperties(10, 10).longOverMinutes()).isEqualTo(10);  // no medium band: allowed
        assertThatThrownBy(() -> new ClipLengthProperties(20, 10)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("long-over-minutes");
        assertThatThrownBy(() -> new ClipLengthProperties(-1, 45)).isInstanceOf(IllegalArgumentException.class);
    }
}
