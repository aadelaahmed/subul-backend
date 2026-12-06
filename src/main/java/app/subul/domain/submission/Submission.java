package app.subul.domain.submission;

import java.time.OffsetDateTime;
import java.util.Set;

/**
 * A suggestion: a link a user sent for a bab, waiting for review or already decided. Carries the names the
 * screens need (who sent it, which bab); {@code userName} is never null. {@code length} is null until it can
 * be computed. {@code status} is one of {@link #STATUSES}.
 */
public record Submission(
        long id, long userId, String userName, String url, String videoKey, long babId, String babName,
        Integer startSec, Integer endSec, String length, String reason, String status, OffsetDateTime createdAt,
        OffsetDateTime expiresAt, Long reviewedBy, OffsetDateTime reviewedAt, String reviewNote, Long clipId) {

    public static final String PENDING = "pending";

    /** Every status a suggestion can have. Only pending ones can be accepted or rejected. */
    public static final Set<String> STATUSES = Set.of(PENDING, "accepted", "rejected", "expired");
}
