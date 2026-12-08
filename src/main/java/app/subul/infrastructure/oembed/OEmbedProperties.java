package app.subul.infrastructure.oembed;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code app.oembed.enabled} (env {@code SUBUL_OEMBED_ENABLED}): look up SoundCloud and Spotify pictures. On by default. */
@ConfigurationProperties("app.oembed")
public record OEmbedProperties(@DefaultValue("true") boolean enabled) {
}
