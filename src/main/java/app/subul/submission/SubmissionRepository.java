package app.subul.submission;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.auth.DisplayNames;
import app.subul.common.Sql;

@Repository
public class SubmissionRepository {

    private final JdbcClient jdbc;

    public SubmissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A suggestion with the names the screens need (who sent it, which bab). {@code userName} is never null. */
    public record SubmissionRow(
            long id, long userId, String userName, String url, String videoKey, long babId, String babName,
            Integer startSec, Integer endSec, String length, String reason, String status, OffsetDateTime createdAt,
            OffsetDateTime expiresAt, Long reviewedBy, OffsetDateTime reviewedAt, String reviewNote, Long clipId) {
    }

    private static final String SELECT = """
            SELECT s.*, u.display_name AS user_name, u.email AS user_email, b.name AS bab_name
            FROM submissions s
            JOIN users u ON u.id = s.user_id
            JOIN babs b ON b.id = s.bab_id
            """;

    private static final RowMapper<SubmissionRow> MAPPER = (rs, n) -> new SubmissionRow(
            rs.getLong("id"), rs.getLong("user_id"),
            DisplayNames.of(rs.getString("user_name"), rs.getString("user_email")), rs.getString("url"),
            rs.getString("video_key"), rs.getLong("bab_id"), rs.getString("bab_name"),
            Sql.nullableInt(rs, "start_sec"), Sql.nullableInt(rs, "end_sec"), rs.getString("length"),
            rs.getString("reason"),
            rs.getString("status"), Sql.timestamp(rs, "created_at"), Sql.timestamp(rs, "expires_at"),
            Sql.nullableLong(rs, "reviewed_by"), Sql.timestamp(rs, "reviewed_at"), rs.getString("review_note"),
            Sql.nullableLong(rs, "clip_id"));

    public long insert(long userId, String url, String videoKey, long babId, Integer startSec, Integer endSec,
                       String length, String reason, OffsetDateTime expiresAt) {
        return jdbc.sql("""
                        INSERT INTO submissions (user_id, url, video_key, bab_id, start_sec, end_sec, length,
                                                 reason, expires_at)
                        VALUES (:userId, :url, :videoKey, :babId, :startSec, :endSec, :length, :reason, :expiresAt)
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("url", url)
                .param("videoKey", videoKey)
                .param("babId", babId)
                .param("startSec", startSec, java.sql.Types.INTEGER)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("length", length)
                .param("reason", reason)
                .param("expiresAt", expiresAt)
                .query(Long.class).single();
    }

    public Optional<SubmissionRow> findById(long id) {
        return jdbc.sql(SELECT + " WHERE s.id = :id").param("id", id).query(MAPPER).optional();
    }

    /** Locks the row so two admins reviewing the same suggestion can't both act on it. */
    public Optional<SubmissionRow> findByIdForUpdate(long id) {
        return jdbc.sql(SELECT + " WHERE s.id = :id FOR UPDATE OF s").param("id", id).query(MAPPER).optional();
    }

    public int countByUserSince(long userId, OffsetDateTime since) {
        return jdbc.sql("SELECT COUNT(*) FROM submissions WHERE user_id = :userId AND created_at >= :since")
                .param("userId", userId)
                .param("since", since)
                .query(Integer.class).single();
    }

    /** Pending suggestions that can still be reviewed (not past their deadline). */
    public int countPending(OffsetDateTime now) {
        return jdbc.sql("SELECT COUNT(*) FROM submissions WHERE status = 'pending' AND expires_at > :now")
                .param("now", now)
                .query(Integer.class).single();
    }

    /** The user's own suggestions, newest first. Fetches limit + 1 rows. */
    public List<SubmissionRow> pageForUser(long userId, long beforeId, int limit) {
        return jdbc.sql(SELECT + """
                        WHERE s.user_id = :userId AND s.id < :beforeId
                        ORDER BY s.id DESC
                        LIMIT :limit
                        """)
                .param("userId", userId)
                .param("beforeId", beforeId)
                .param("limit", limit + 1)
                .query(MAPPER).list();
    }

    /** Suggestions in one status for the review screen. Pending ones that already ran out are left out. */
    public List<SubmissionRow> findByStatus(String status, OffsetDateTime now, int limit) {
        return jdbc.sql(SELECT + """
                        WHERE s.status = :status
                          AND (s.status <> 'pending' OR s.expires_at > :now)
                        ORDER BY s.video_key, s.created_at
                        LIMIT :limit
                        """)
                .param("status", status)
                .param("now", now)
                .param("limit", limit)
                .query(MAPPER).list();
    }

    /** Clips that already exist for these videos, so the admin can attach a suggestion to one. */
    public List<ExistingClip> existingClipsFor(Collection<String> videoKeys) {
        if (videoKeys.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT v.platform || ':' || v.external_id AS video_key, c.id AS clip_id, c.title
                        FROM clips c JOIN videos v ON v.id = c.video_id
                        WHERE v.platform || ':' || v.external_id IN (:keys)
                        ORDER BY c.id
                        """)
                .param("keys", videoKeys)
                .query((rs, n) -> new ExistingClip(rs.getString("video_key"), rs.getLong("clip_id"), rs.getString("title")))
                .list();
    }

    public record ExistingClip(String videoKey, long clipId, String title) {
    }

    public void markAccepted(long id, long clipId, long reviewerId, String note, OffsetDateTime now) {
        jdbc.sql("""
                        UPDATE submissions
                        SET status = 'accepted', clip_id = :clipId, reviewed_by = :reviewerId,
                            reviewed_at = :now, review_note = :note
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("clipId", clipId)
                .param("reviewerId", reviewerId)
                .param("now", now)
                .param("note", note, java.sql.Types.VARCHAR)
                .update();
    }

    public void markRejected(long id, long reviewerId, String note, OffsetDateTime now) {
        jdbc.sql("""
                        UPDATE submissions
                        SET status = 'rejected', reviewed_by = :reviewerId, reviewed_at = :now, review_note = :note
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("reviewerId", reviewerId)
                .param("now", now)
                .param("note", note, java.sql.Types.VARCHAR)
                .update();
    }

    /** The hourly job: pending suggestions past their deadline become expired. Returns how many. */
    public int expireDue(OffsetDateTime now) {
        return jdbc.sql("UPDATE submissions SET status = 'expired' WHERE status = 'pending' AND expires_at <= :now")
                .param("now", now)
                .update();
    }
}
