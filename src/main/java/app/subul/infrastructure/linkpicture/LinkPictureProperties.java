package app.subul.infrastructure.linkpicture;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.link-pictures} (doc 38): fetch the picture of TikTok, Instagram and Facebook links with yt-dlp.
 *
 * @param enabled {@code SUBUL_LINK_PICTURES_ENABLED}: false never runs yt-dlp (those clips show Subul's picture
 *                until an admin gives them one)
 * @param ytDlp   {@code SUBUL_YT_DLP}: the yt-dlp program, a name on the PATH or a full path (the Docker image has
 *                /usr/local/bin/yt-dlp)
 * @param timeout how long one link may take, yt-dlp and the download together
 */
@ConfigurationProperties("app.link-pictures")
public record LinkPictureProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("yt-dlp") String ytDlp,
        @DefaultValue("45s") Duration timeout) {
}
