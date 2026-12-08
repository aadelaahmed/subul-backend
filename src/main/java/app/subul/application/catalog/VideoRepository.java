package app.subul.application.catalog;

import java.time.OffsetDateTime;
import java.util.Optional;

import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.domain.catalog.VideoRef;

/** Port: where videos (the links clips point into) are stored. Implemented in {@code infrastructure.persistence}. */
public interface VideoRepository {

    Optional<Video> findById(long id);

    Optional<Video> findByRef(String platform, String externalId);

    /**
     * Inserts the video, or refreshes the row for the same (platform, external id). Metadata and the source
     * only overwrite when given, so a later call without them never erases what we already know.
     */
    Video upsert(VideoRef ref, VideoMetadata meta, Long sourceId, OffsetDateTime now);

    /** Lets an admin fill in a title when there is no metadata (no API key, or other sites). */
    void setTitleIfMissing(long id, String title);

    /** The links with these keys ({@code platform:externalId}) that have a row. */
    java.util.List<Video> findByKeys(java.util.Collection<String> keys);
}
