package app.subul.domain.catalog;

import java.time.OffsetDateTime;

/**
 * The picture to show for a video. YouTube serves a thumbnail for every video at a fixed address, so
 * one is shown even when we never got metadata (no API key, quota used up, or the lookup failed). For a TikTok,
 * Instagram or Facebook link, whose site gives none, it is the copy this server fetched and keeps (doc 38).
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

    /**
     * As {@link #forVideo(String, String, String)}, then the copy kept on this server: {@code storedAt} is when it
     * was fetched (videos.picture_at), null when there is none.
     */
    public static String forVideo(String platform, String externalId, String stored, long videoId,
                                  OffsetDateTime storedAt) {
        String picture = forVideo(platform, externalId, stored);
        if (picture == null && storedAt != null) {
            return storedCopyPath(videoId, storedAt.toInstant().toEpochMilli());
        }
        return picture;
    }

    /**
     * Where the app loads a link's picture kept on this server, with the time it was saved: a new copy has a new
     * address, so phones never keep showing an old one from their cache.
     */
    public static String storedCopyPath(long videoId, long version) {
        return "/api/v1/videos/" + videoId + "/picture?v=" + version;
    }
}
