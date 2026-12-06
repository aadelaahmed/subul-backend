package app.subul.domain.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DisplayNamesTest {

    @Test
    void usesTheNameWhenThereIsOne() {
        assertThat(DisplayNames.of("  Ali  ", "ali@example.com")).isEqualTo("Ali");
    }

    @Test
    void fallsBackToTheEmailLocalPartThenToMustakhdim() {
        assertThat(DisplayNames.of(null, "omar.k@example.com")).isEqualTo("omar.k");
        assertThat(DisplayNames.of("   ", "omar.k@example.com")).isEqualTo("omar.k");
        assertThat(DisplayNames.of(null, "@example.com")).isEqualTo(DisplayNames.FALLBACK);
        assertThat(DisplayNames.of("", null)).isEqualTo(DisplayNames.FALLBACK);
        assertThat(DisplayNames.FALLBACK).isEqualTo("مستخدم");
    }

    @Test
    void cleanTurnsBlankIntoNullSoItNeverOverwritesARealName() {
        assertThat(DisplayNames.clean(null)).isNull();
        assertThat(DisplayNames.clean("  ")).isNull();
        assertThat(DisplayNames.clean(" Sara ")).isEqualTo("Sara");
    }
}
