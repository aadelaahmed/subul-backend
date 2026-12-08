package app.subul.application.catalog;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** Port: the pictures this server fetched for links (table {@code video_pictures}, doc 38). One per link at most. */
public interface VideoPictureRepository {

    /** A link that needs its picture: its id and its stored url. */
    record Wanted(long videoId, String url) {
    }

    Optional<StoredPicture> find(long videoId);

    /**
     * Links on [hosts] (or their subdomains) that a clip uses, whose site gave no picture, with no copy here yet,
     * tried fewer than [maxTries] times and not since [retryBefore]; the longest waiting first, at most [limit].
     */
    List<Wanted> wanted(List<String> hosts, int maxTries, OffsetDateTime retryBefore, int limit);

    /** Keeps the link's picture (and sets videos.picture_at, so every clip with this link shows it). */
    void save(long videoId, byte[] jpeg, int width, int height, OffsetDateTime at);

    /** Counts a failed try. */
    void markTried(long videoId, OffsetDateTime at);
}
