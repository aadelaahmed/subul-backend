package app.subul.infrastructure.youtube;

import java.time.Duration;
import java.time.format.DateTimeParseException;

/** Converts YouTube's ISO-8601 durations ("PT1H2M3S", "P1DT2H") to seconds. */
final class YouTubeDurations {

    private YouTubeDurations() {
    }

    static Integer toSeconds(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            long seconds = Duration.parse(iso).getSeconds();
            // Live streams report P0D; treat "no length" as unknown rather than zero.
            return seconds > 0 && seconds < Integer.MAX_VALUE ? (int) seconds : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
