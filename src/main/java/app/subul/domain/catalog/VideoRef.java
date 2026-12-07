package app.subul.domain.catalog;

/**
 * A link (to watch or to listen to) reduced to what identifies it.
 *
 * @param platform     "youtube" or "other"
 * @param externalId   the YouTube video id, or the normalized URL for other sites
 * @param canonicalUrl a clean link to the video without tracking or time parameters
 * @param startSec     a start time found in the link (e.g. {@code &t=90}), or null
 * @param host         the site, lower-case without "www.", as {@link LinkSites} reads it: {@code youtube.com},
 *                     {@code music.youtube.com}, {@code soundcloud.com}... (every other YouTube form is youtube.com)
 */
public record VideoRef(String platform, String externalId, String canonicalUrl, Integer startSec, String host) {

    public static final String YOUTUBE = "youtube";
    public static final String OTHER = "other";

    /** The key used to group duplicate suggestions, e.g. {@code youtube:dQw4w9WgXcQ}. */
    public String key() {
        return platform + ":" + externalId;
    }
}
