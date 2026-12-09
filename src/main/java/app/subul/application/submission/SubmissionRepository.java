package app.subul.application.submission;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import app.subul.domain.submission.ExistingClip;
import app.subul.domain.submission.Submission;

/** Port: where suggestions are stored. Implemented in {@code infrastructure.persistence}. */
public interface SubmissionRepository {

    /** {@code url} and {@code videoKey}: the video link, or null; {@code audioUrl} and {@code audioKey}: the audio link, or null. */
    long insert(long userId, String url, String videoKey, String audioUrl, String audioKey, long babId,
                Integer startSec, Integer endSec,
                String length, String reason, String title, OffsetDateTime expiresAt);

    Optional<Submission> findById(long id);

    /** Locks the row until the transaction ends, so two admins can't review it at once. */
    Optional<Submission> findByIdForUpdate(long id);

    int countByUserSince(long userId, OffsetDateTime since);

    /** Pending and not expired at {@code now}. */
    int countPending(OffsetDateTime now);

    /** The user's suggestions with an id below {@code beforeId}, newest first. */
    List<Submission> pageForUser(long userId, long beforeId, int limit);

    List<Submission> findByStatus(String status, OffsetDateTime now, int limit);

    /** Suggestions in one status, newest first (pending ones that ran out are left out). */
    List<Submission> listByStatus(String status, OffsetDateTime now, int limit);

    /** How many suggestions in this status (pending: not run out) share this link key, as their group key. */
    int countSameLink(String groupKey, String status, OffsetDateTime now);

    /** The user's edit of a pending suggestion: every field, the bab's name, version + 1, edited_at. */
    void update(long id, String url, String videoKey, String audioUrl, String audioKey, long babId, Integer startSec,
                Integer endSec, String length, String reason, String title, OffsetDateTime now);

    /** Clips we already have with any of these links, video or audio ({@code platform:externalId} keys): one row per key matched. */
    List<ExistingClip> existingClipsFor(Collection<String> videoKeys);

    void markAccepted(long id, long clipId, long reviewerId, String note, OffsetDateTime now);

    void markRejected(long id, long reviewerId, String note, OffsetDateTime now);

    /** Marks pending suggestions whose review window ended as expired. @return how many */
    int expireDue(OffsetDateTime now);
}
