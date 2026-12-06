package app.subul.clip;

import static app.subul.TestFixtures.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ClipLengthTest {

    @Test
    void parseAcceptsTheThreeKindsAndKeepsNullAsNotGiven() {
        assertThat(ClipLength.parse(null, "length")).isNull();
        assertThat(ClipLength.parse(" short ", "length")).isEqualTo("short");
        assertThat(ClipLength.parse("medium", "length")).isEqualTo("medium");
        assertThat(ClipLength.parse("long", "length")).isEqualTo("long");
        assertThat(ClipLength.VALUES).containsExactly("short", "medium", "long");
    }

    @Test
    void anythingElseIsABadRequestNamingTheField() {
        for (String bad : new String[] {"tiny", "SHORT", "", "  "}) {
            assertThat(assertApiError(() -> ClipLength.parse(bad, "length"), HttpStatus.BAD_REQUEST).fieldErrors())
                    .containsKey("length");
        }
    }

    @Test
    void requireRefusesAMissingValue() {
        assertThat(ClipLength.require("medium", "length")).isEqualTo("medium");
        assertThat(assertApiError(() -> ClipLength.require(null, "length"), HttpStatus.BAD_REQUEST).fieldErrors())
                .containsKey("length");
    }
}
