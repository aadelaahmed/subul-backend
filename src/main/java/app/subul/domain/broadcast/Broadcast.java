package app.subul.domain.broadcast;

import java.time.OffsetDateTime;

/**
 * An admin's message to every user (NEXT-TASKS N18): pushed to the phones through Firebase, and shown in the app as an
 * announcement for a while. {@code clipId}: the clip it opens, or null ({@code clipTitle} with it; both null once that
 * clip is deleted). {@code pushed}: Firebase accepted it; {@code pushError}: why not, when it did not (or push is not set
 * up on this server).
 */
public record Broadcast(long id, String title, String body, Long clipId, String clipTitle, OffsetDateTime sentAt,
                        boolean pushed, String pushError) {

    public static final int TITLE_MAX = 80;
    public static final int BODY_MAX = 300;
}
