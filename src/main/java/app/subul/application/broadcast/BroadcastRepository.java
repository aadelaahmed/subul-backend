package app.subul.application.broadcast;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import app.subul.domain.broadcast.Broadcast;

/** Port: the admin's broadcasts (V11 {@code broadcasts}). Implemented by {@code infrastructure.persistence}. */
public interface BroadcastRepository {

    long insert(String title, String body, Long clipId, Long sentBy, OffsetDateTime sentAt);

    /** What Firebase answered: accepted, or the reason it did not (also "not set up"). */
    void markPushed(long id, boolean pushed, String error);

    Optional<Broadcast> findById(long id);

    /** Newest first. */
    List<Broadcast> recent(int limit);

    int countSince(OffsetDateTime since);

    /** The newest one sent at or after {@code since}. */
    Optional<Broadcast> latestSince(OffsetDateTime since);
}
