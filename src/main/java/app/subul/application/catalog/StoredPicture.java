package app.subul.application.catalog;

import java.time.OffsetDateTime;

/** A picture kept on this server (doc 38): always a JPEG it made itself, and when it was saved. */
public record StoredPicture(byte[] jpeg, int width, int height, OffsetDateTime updatedAt) {

    /**
     * The long side of a kept picture: sharp in the clip page's arch on a big phone, and about 50-80 KB, so a
     * thousand of them take some 60 MB of the database.
     */
    public static final int MAX_SIDE = 800;
}
