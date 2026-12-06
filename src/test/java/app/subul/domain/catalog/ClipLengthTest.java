package app.subul.domain.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import app.subul.domain.DomainException.Reason;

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
            assertThat(assertDomainError(() -> ClipLength.parse(bad, "length"), Reason.INVALID).fieldErrors())
                    .containsKey("length");
        }
    }

    @Test
    void requireRefusesAMissingValue() {
        assertThat(ClipLength.require("medium", "length")).isEqualTo("medium");
        assertThat(assertDomainError(() -> ClipLength.require(null, "length"), Reason.INVALID).fieldErrors())
                .containsKey("length");
    }
}
