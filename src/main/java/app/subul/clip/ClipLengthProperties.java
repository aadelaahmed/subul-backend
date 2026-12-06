package app.subul.clip;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where short ends and long starts ({@code app.clip-lengths.*}), in whole minutes: under
 * {@code shortUnderMinutes} is short, over {@code longOverMinutes} is long, and from one to the other
 * (both included) is medium. The defaults are 8 and 45.
 * <p>
 * {@link ClipLengths} sorts every clip with them. The app shows them under each kind
 * ({@code GET /api/v1/clip-lengths}, so a change needs no app release), and migrations V3 and V4 used them
 * to label the clips that existed before (Flyway placeholders in application.yml). A change applies to
 * clips added or re-timed afterwards; existing clips keep their label.
 */
@ConfigurationProperties("app.clip-lengths")
public record ClipLengthProperties(int shortUnderMinutes, int longOverMinutes) {

    public static final int DEFAULT_SHORT_UNDER = 8;
    public static final int DEFAULT_LONG_OVER = 45;

    public ClipLengthProperties {
        shortUnderMinutes = shortUnderMinutes == 0 ? DEFAULT_SHORT_UNDER : shortUnderMinutes;
        longOverMinutes = longOverMinutes == 0 ? DEFAULT_LONG_OVER : longOverMinutes;
        if (shortUnderMinutes < 1) {
            throw new IllegalArgumentException("app.clip-lengths.short-under-minutes must be 1 or more, got "
                    + shortUnderMinutes);
        }
        if (longOverMinutes < shortUnderMinutes) {
            throw new IllegalArgumentException("app.clip-lengths.long-over-minutes (" + longOverMinutes
                    + ") must not be below short-under-minutes (" + shortUnderMinutes + ")");
        }
    }
}
