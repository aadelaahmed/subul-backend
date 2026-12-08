package app.subul.application.catalog;

import java.time.OffsetDateTime;
import java.util.Optional;

/** Port: the pictures admins give clips (table {@code clip_pictures}, doc 38). One per clip at most. */
public interface ClipPictureRepository {

    Optional<StoredPicture> find(long clipId);

    /** Adds or replaces the clip's picture. */
    void save(long clipId, byte[] jpeg, int width, int height, OffsetDateTime at);

    /** @return whether there was one */
    boolean delete(long clipId);
}
