package app.subul.domain.catalog;

/**
 * The picture to show for a video. YouTube serves a thumbnail for every video at a fixed address, so
 * one is shown even when we never got metadata (no API key, quota used up, or the lookup failed).
 */
public final class Thumbnails {

    private Thumbnails() {
    }

    /** The stored thumbnail, else YouTube's standard one (480x360) for YouTube videos, else null. */
    public static String forVideo(String platform, String externalId, String stored) {
        if (stored != null && !stored.isBlank()) {
            return stored;
        }
        if (VideoRef.YOUTUBE.equals(platform) && externalId != null && !externalId.isBlank()) {
            return "https://i.ytimg.com/vi/" + externalId + "/hqdefault.jpg";
        }
        return null;
    }
}
