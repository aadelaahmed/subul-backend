package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.submission.SubmissionRepository;
import app.subul.domain.account.DisplayNames;
import app.subul.domain.submission.ExistingClip;
import app.subul.domain.submission.Submission;

@Repository
class JdbcSubmissionRepository implements SubmissionRepository {

    private final JdbcClient jdbc;

    JdbcSubmissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT s.*, u.display_name AS user_name, u.email AS user_email, COALESCE(b.name, s.bab_name) AS current_bab_name
            FROM submissions s
            JOIN users u ON u.id = s.user_id
            LEFT JOIN babs b ON b.id = s.bab_id
            """;

    private static final RowMapper<Submission> MAPPER = (rs, n) -> new Submission(
            rs.getLong("id"), rs.getLong("user_id"),
            DisplayNames.of(rs.getString("user_name"), rs.getString("user_email")), rs.getString("url"),
            rs.getString("video_key"), rs.getString("audio_url"), rs.getString("audio_key"),
            Sql.nullableLong(rs, "bab_id"), rs.getString("current_bab_name"),
            Sql.nullableInt(rs, "start_sec"), Sql.nullableInt(rs, "end_sec"), rs.getString("length"),
            rs.getString("reason"),
            rs.getString("status"), Sql.timestamp(rs, "created_at"), Sql.timestamp(rs, "expires_at"),
            Sql.nullableLong(rs, "reviewed_by"), Sql.timestamp(rs, "reviewed_at"), rs.getString("review_note"),
            Sql.nullableLong(rs, "clip_id"), rs.getInt("version"), Sql.timestamp(rs, "edited_at"),
            rs.getString("title"));

    public long insert(long userId, String url, String videoKey, String audioUrl, String audioKey, long babId,
                       Integer startSec, Integer endSec, String length, String reason, String title,
                       OffsetDateTime expiresAt) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO submissions (user_id, url, video_key, audio_url, audio_key, bab_id, bab_name, start_sec,
                                                 end_sec, length, reason, title, expires_at)
                        VALUES (:userId, :url, :videoKey, :audioUrl, :audioKey, :babId,
                                (SELECT name FROM babs WHERE id = :babId), :startSec, :endSec, :length,
                                :reason, :title, :expiresAt)
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("url", url, java.sql.Types.VARCHAR)
                .param("videoKey", videoKey, java.sql.Types.VARCHAR)
                .param("audioUrl", audioUrl, java.sql.Types.VARCHAR)
                .param("audioKey", audioKey, java.sql.Types.VARCHAR)
                .param("babId", babId)
                .param("startSec", startSec, java.sql.Types.INTEGER)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("length", length)
                .param("reason", reason, java.sql.Types.VARCHAR)
                .param("title", title, java.sql.Types.VARCHAR)
                .param("expiresAt", expiresAt)
                .query(Long.class).single());
    }

    public Optional<Submission> findById(long id) {
        return jdbc.sql(SELECT + " WHERE s.id = :id").param("id", id).query(MAPPER).optional();
    }

    /** Locks the row so two admins reviewing the same suggestion can't both act on it. */
    public Optional<Submission> findByIdForUpdate(long id) {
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
    public List<Submission> pageForUser(long userId, long beforeId, int limit) {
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
    public List<Submission> findByStatus(String status, OffsetDateTime now, int limit) {
        return jdbc.sql(SELECT + """
                        WHERE s.status = :status
                          AND (s.status <> 'pending' OR s.expires_at > :now)
                        ORDER BY COALESCE(s.video_key, s.audio_key), s.created_at
                        LIMIT :limit
                        """)
                .param("status", status)
                .param("now", now)
                .param("limit", limit)
                .query(MAPPER).list();
    }

    public List<Submission> listByStatus(String status, OffsetDateTime now, int limit) {
        return jdbc.sql(SELECT + """
                        WHERE s.status = :status
                          AND (s.status <> 'pending' OR s.expires_at > :now)
                        ORDER BY s.created_at DESC, s.id DESC
                        LIMIT :limit
                        """)
                .param("status", status)
                .param("now", now)
                .param("limit", limit)
                .query(MAPPER).list();
    }

    public int countSameLink(String groupKey, String status, OffsetDateTime now) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM submissions
                        WHERE COALESCE(video_key, audio_key) = :key AND status = :status
                          AND (status <> 'pending' OR expires_at > :now)
                        """)
                .param("key", groupKey)
                .param("status", status)
                .param("now", now)
                .query(Integer.class).single();
    }

    public void update(long id, String url, String videoKey, String audioUrl, String audioKey, long babId,
                       Integer startSec, Integer endSec, String length, String reason, String title, OffsetDateTime now) {
        Sql.write(() -> jdbc.sql("""
                        UPDATE submissions
                        SET url = :url, video_key = :videoKey, audio_url = :audioUrl, audio_key = :audioKey,
                            bab_id = :babId, bab_name = (SELECT name FROM babs WHERE id = :babId),
                            start_sec = :startSec, end_sec = :endSec, length = :length, reason = :reason, title = :title,
                            version = version + 1, edited_at = :now
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("url", url, java.sql.Types.VARCHAR)
                .param("videoKey", videoKey, java.sql.Types.VARCHAR)
                .param("audioUrl", audioUrl, java.sql.Types.VARCHAR)
                .param("audioKey", audioKey, java.sql.Types.VARCHAR)
                .param("babId", babId)
                .param("startSec", startSec, java.sql.Types.INTEGER)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("length", length, java.sql.Types.VARCHAR)
                .param("reason", reason, java.sql.Types.VARCHAR)
                .param("title", title, java.sql.Types.VARCHAR)
                .param("now", now)
                .update());
    }

    /** Clips that already have one of these links (video or audio), so the admin can attach a suggestion to one. */
    public List<ExistingClip> existingClipsFor(Collection<String> videoKeys) {
        if (videoKeys.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT DISTINCT v.platform || ':' || v.external_id AS video_key, c.id AS clip_id, c.title,
                               c.start_sec, c.end_sec, c.is_published, v.duration_sec,
                               ARRAY(SELECT b.name FROM clip_babs cb JOIN babs b ON b.id = cb.bab_id
                                     WHERE cb.clip_id = c.id ORDER BY b.sort_order, b.id) AS bab_names
                        FROM clips c JOIN videos v ON v.id IN (c.video_id, c.audio_id)
                        WHERE v.platform || ':' || v.external_id IN (:keys)
                        ORDER BY clip_id
                        """)
                .param("keys", videoKeys)
                .query((rs, n) -> new ExistingClip(rs.getString("video_key"), rs.getLong("clip_id"), rs.getString("title"),
                        rs.getInt("start_sec"), (Integer) rs.getObject("end_sec"), rs.getBoolean("is_published"),
                        List.of((String[]) rs.getArray("bab_names").getArray()), (Integer) rs.getObject("duration_sec")))
                .list();
    }

    public void markAccepted(long id, long clipId, long reviewerId, String note, OffsetDateTime now) {
        Sql.write(() -> jdbc.sql("""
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
                .update());
    }

    public void markRejected(long id, long reviewerId, String note, OffsetDateTime now) {
        Sql.write(() -> jdbc.sql("""
                        UPDATE submissions
                        SET status = 'rejected', reviewed_by = :reviewerId, reviewed_at = :now, review_note = :note
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("reviewerId", reviewerId)
                .param("now", now)
                .param("note", note, java.sql.Types.VARCHAR)
                .update());
    }

    /** The hourly job: pending suggestions past their deadline become expired. Returns how many. */
    public int expireDue(OffsetDateTime now) {
        return Sql.write(() -> jdbc.sql("UPDATE submissions SET status = 'expired' WHERE status = 'pending' AND expires_at <= :now")
                .param("now", now)
                .update());
    }
}
