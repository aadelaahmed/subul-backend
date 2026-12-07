package app.subul.application.catalog;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import app.subul.domain.catalog.LinkSites;

/**
 * {@code app.videos.*}: which sites' links are accepted as a clip's video link (env {@code SUBUL_VIDEO_HOSTS}) and as
 * its audio link (env {@code SUBUL_AUDIO_HOSTS}). Empty or "*" = any http(s) link. See {@link LinkSites} for how a
 * site that matches both lists is decided.
 */
@ConfigurationProperties("app.videos")
public record VideoSettings(@DefaultValue List<String> allowedHosts, @DefaultValue List<String> audioHosts) {

    public LinkSites sites() {
        return new LinkSites(allowedHosts, audioHosts);
    }
}
