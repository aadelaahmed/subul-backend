package app.subul.application.catalog;

import org.springframework.boot.context.properties.ConfigurationProperties;

import app.subul.domain.catalog.LengthBands;

/**
 * {@code app.clip-lengths.*} (env {@code SUBUL_SHORT_UNDER_MINUTES}, {@code SUBUL_LONG_OVER_MINUTES}). Binding
 * only: the defaults and rules live in {@link LengthBands}, checked here so a bad value stops the server at start.
 */
@ConfigurationProperties("app.clip-lengths")
public record ClipLengthSettings(int shortUnderMinutes, int longOverMinutes) {

    public ClipLengthSettings {
        LengthBands checked = new LengthBands(shortUnderMinutes, longOverMinutes);
        shortUnderMinutes = checked.shortUnderMinutes();
        longOverMinutes = checked.longOverMinutes();
    }

    public LengthBands bands() {
        return new LengthBands(shortUnderMinutes, longOverMinutes);
    }
}
