package app.subul.application.catalog;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.videos.*}: which sites' links are accepted (env {@code SUBUL_VIDEO_HOSTS}). Empty or "*" = any
 * http(s) link.
 */
@ConfigurationProperties("app.videos")
public record VideoSettings(@DefaultValue List<String> allowedHosts) {
}
