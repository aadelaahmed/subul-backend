package app.subul.domain.submission;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A suggestion: links a user sent for a bab, waiting for review or already decided. Carries the names the
 * screens need (who sent it, which bab); {@code userName} is never null. {@code length} is null until it can
 * be computed. {@code status} is one of {@link #STATUSES}.
 * <p>
 * A video link ({@code url}), an audio link ({@code audioUrl}), or both; never neither. Each has its key
 * ({@code platform:externalId}, e.g. {@code youtube:dQw4w9WgXcQ}), null when that link is missing.
 * <p>
 * {@code babId} is null once its bab was deleted; {@code babName} stays (doc 39). {@code clipId} is null for an accepted
 * suggestion whose clip was deleted since. {@code version} counts the user's edits (1 when sent); {@code editedAt} is the
 * last one, null when never edited. {@code title} is the clip title the user gave, if any (N17).
 */
public record Submission(
        long id, long userId, String userName, String url, String videoKey, String audioUrl, String audioKey,
        Long babId, String babName, Integer startSec, Integer endSec, String length, String reason, String status,
        OffsetDateTime createdAt, OffsetDateTime expiresAt, Long reviewedBy, OffsetDateTime reviewedAt,
        String reviewNote, Long clipId, int version, OffsetDateTime editedAt, String title) {

    /** Without a title from the user. */
    public Submission(long id, long userId, String userName, String url, String videoKey, String audioUrl,
                      String audioKey, Long babId, String babName, Integer startSec, Integer endSec, String length,
                      String reason, String status, OffsetDateTime createdAt, OffsetDateTime expiresAt,
                      Long reviewedBy, OffsetDateTime reviewedAt, String reviewNote, Long clipId, int version,
                      OffsetDateTime editedAt) {
        this(id, userId, userName, url, videoKey, audioUrl, audioKey, babId, babName, startSec, endSec, length,
                reason, status, createdAt, expiresAt, reviewedBy, reviewedAt, reviewNote, clipId, version, editedAt, null);
    }

    /** A suggestion never edited (version 1). */
    public Submission(long id, long userId, String userName, String url, String videoKey, String audioUrl,
                      String audioKey, long babId, String babName, Integer startSec, Integer endSec, String length,
                      String reason, String status, OffsetDateTime createdAt, OffsetDateTime expiresAt,
                      Long reviewedBy, OffsetDateTime reviewedAt, String reviewNote, Long clipId) {
        this(id, userId, userName, url, videoKey, audioUrl, audioKey, (Long) babId, babName, startSec, endSec, length,
                reason, status, createdAt, expiresAt, reviewedBy, reviewedAt, reviewNote, clipId, 1, null, null);
    }

    public static final String PENDING = "pending";

    /** Every status a suggestion can have. Only pending ones can be accepted or rejected. */
    public static final Set<String> STATUSES = Set.of(PENDING, "accepted", "rejected", "expired");

    /** What groups suggestions for review: the video link's key, or the audio link's when there is none. */
    public String groupKey() {
        return videoKey != null ? videoKey : audioKey;
    }

    /** The keys of the links it has: one or two. */
    public Set<String> keys() {
        return Stream.of(videoKey, audioKey).filter(k -> k != null).collect(Collectors.toSet());
    }
}
