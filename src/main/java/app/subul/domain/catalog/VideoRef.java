package app.subul.domain.catalog;

/**
 * A video link reduced to what identifies it.
 *
 * @param platform     "youtube" or "other"
 * @param externalId   the YouTube video id, or the normalized URL for other sites
 * @param canonicalUrl a clean link to the video without tracking or time parameters
 * @param startSec     a start time found in the link (e.g. {@code &t=90}), or null
 */
public record VideoRef(String platform, String externalId, String canonicalUrl, Integer startSec) {

    public static final String YOUTUBE = "youtube";
    public static final String OTHER = "other";

    /** The key used to group duplicate suggestions, e.g. {@code youtube:dQw4w9WgXcQ}. */
    public String key() {
        return platform + ":" + externalId;
    }
}
