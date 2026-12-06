package app.subul.application.submission;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import app.subul.domain.submission.ExistingClip;
import app.subul.domain.submission.Submission;

/** Port: where suggestions are stored. Implemented in {@code infrastructure.persistence}. */
public interface SubmissionRepository {

    long insert(long userId, String url, String videoKey, long babId, Integer startSec, Integer endSec,
                String length, String reason, OffsetDateTime expiresAt);

    Optional<Submission> findById(long id);

    /** Locks the row until the transaction ends, so two admins can't review it at once. */
    Optional<Submission> findByIdForUpdate(long id);

    int countByUserSince(long userId, OffsetDateTime since);

    /** Pending and not expired at {@code now}. */
    int countPending(OffsetDateTime now);

    /** The user's suggestions with an id below {@code beforeId}, newest first. */
    List<Submission> pageForUser(long userId, long beforeId, int limit);

    List<Submission> findByStatus(String status, OffsetDateTime now, int limit);

    /** Clips we already have from these videos ({@code platform:externalId} keys). */
    List<ExistingClip> existingClipsFor(Collection<String> videoKeys);

    void markAccepted(long id, long clipId, long reviewerId, String note, OffsetDateTime now);

    void markRejected(long id, long reviewerId, String note, OffsetDateTime now);

    /** Marks pending suggestions whose review window ended as expired. @return how many */
    int expireDue(OffsetDateTime now);
}
