package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LengthBandsTest {

    @Test
    void missingValuesFallBackTo8And45() {
        LengthBands none = new LengthBands(0, 0);
        assertThat(none.shortUnderMinutes()).isEqualTo(8);
        assertThat(none.longOverMinutes()).isEqualTo(45);
        assertThat(new LengthBands(5, 30)).isEqualTo(new LengthBands(5, 30));
    }

    @Test
    void longMustNotStartBeforeShortEnds() {
        assertThat(new LengthBands(10, 10).longOverMinutes()).isEqualTo(10);  // no medium band: allowed
        assertThatThrownBy(() -> new LengthBands(20, 10)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("long-over-minutes");
        assertThatThrownBy(() -> new LengthBands(-1, 45)).isInstanceOf(IllegalArgumentException.class);
    }
}
