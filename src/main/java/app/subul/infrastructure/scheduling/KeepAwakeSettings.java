package app.subul.infrastructure.scheduling;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.keep-awake.*}: the server calls its own public address every {@code everyMinutes} so Render's free plan
 * never stops it for lack of visits (it stops after 15 minutes). {@code url} is the public address, on Render
 * {@code RENDER_EXTERNAL_URL}; blank (the laptop, tests) or {@code enabled} false: nothing runs.
 */
@ConfigurationProperties("app.keep-awake")
public record KeepAwakeSettings(boolean enabled, String url, int everyMinutes) {

    public KeepAwakeSettings {
        url = url == null ? "" : url.strip();
        if (everyMinutes == 0) {
            everyMinutes = 10;
        }
        if (everyMinutes < 1 || everyMinutes >= 15) {
            throw new IllegalArgumentException(
                    "app.keep-awake.every-minutes must be 1 to 14 (Render stops the server after 15 idle minutes), got "
                            + everyMinutes);
        }
    }

    /** On, with an address to call. */
    public boolean active() {
        return enabled && !url.isEmpty();
    }
}
