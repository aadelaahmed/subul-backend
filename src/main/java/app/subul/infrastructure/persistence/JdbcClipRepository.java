package app.subul.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.ClipRepository;
import app.subul.application.shared.Cursor;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.OpenUrls;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.Thumbnails;

@Repository
class JdbcClipRepository implements ClipRepository {

    private final JdbcClient jdbc;

    JdbcClipRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SELECT = """
            SELECT c.id, c.title, c.summary, c.start_sec, c.end_sec, c.is_published, c.length, c.length_manual,
                   v.id AS video_id, v.platform, v.external_id, v.url AS video_url, v.title AS video_title,
                   v.channel_title, v.duration_sec, v.thumbnail_url,
                   s.id AS source_id, s.name AS source_name,
                   %s AS sort_key
            FROM clips c
            JOIN videos v ON v.id = c.video_id
            LEFT JOIN sources s ON s.id = v.source_id
            """;

    private static final RowMapper<RankedClip> MAPPER = (rs, n) -> {
        Long sourceId = Sql.nullableLong(rs, "source_id");
        int start = rs.getInt("start_sec");
        String platform = rs.getString("platform");
        String externalId = rs.getString("external_id");
        String videoUrl = rs.getString("video_url");
        ClipView view = new ClipView(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("summary"),
                start,
                Sql.nullableInt(rs, "end_sec"),
                OpenUrls.forClip(platform, externalId, videoUrl, start),
                OpenUrls.opensAtStart(platform, videoUrl, start),
                rs.getString("length"),
                new ClipView.VideoInfo(rs.getLong("video_id"), platform, rs.getString("video_title"),
                        rs.getString("channel_title"), Sql.nullableInt(rs, "duration_sec"),
                        Thumbnails.forVideo(platform, externalId, rs.getString("thumbnail_url"))),
                sourceId == null ? null : new ClipView.SourceInfo(sourceId, rs.getString("source_name")));
        return new RankedClip(view, rs.getLong("sort_key"), rs.getBoolean("is_published"), rs.getBoolean("length_manual"));
    };

    /**
     * Published clips in a bab, in the admin's order. Fetches limit + 1 rows to detect a next page.
     *
     * @param length "short", "medium" or "long" to list only those, or null for all
     */
    public List<RankedClip> pageForBab(long babId, String length, Cursor after, int limit) {
        return jdbc.sql(SELECT.formatted("cb.sort_order") + """
                        JOIN clip_babs cb ON cb.clip_id = c.id
                        WHERE cb.bab_id = :babId
                          AND c.is_published
                          AND (CAST(:length AS text) IS NULL OR c.length = :length)
                          AND (cb.sort_order, c.id) > (:afterSort, :afterId)
                        ORDER BY cb.sort_order, c.id
                        LIMIT :limit
                        """)
                .param("babId", babId)
                .param("length", length, java.sql.Types.VARCHAR)
                .param("afterSort", after.sortKey())
                .param("afterId", after.id())
                .param("limit", limit + 1)
                .query(MAPPER).list();
    }

    /** Every clip in a bab, published or not, for the admin screen. */
    public List<RankedClip> allForBab(long babId) {
        return jdbc.sql(SELECT.formatted("cb.sort_order") + """
                        JOIN clip_babs cb ON cb.clip_id = c.id
                        WHERE cb.bab_id = :babId
                        ORDER BY cb.sort_order, c.id
                        """)
                .param("babId", babId)
                .query(MAPPER).list();
    }

    /** Published clips from one source, newest first. */
    public List<RankedClip> pageForSource(long sourceId, Cursor after, int limit) {
        long beforeId = after == Cursor.START ? Long.MAX_VALUE : after.id();
        return jdbc.sql(SELECT.formatted("c.id") + """
                        WHERE v.source_id = :sourceId
                          AND c.is_published
                          AND c.id < :beforeId
                        ORDER BY c.id DESC
                        LIMIT :limit
                        """)
                .param("sourceId", sourceId)
                .param("beforeId", beforeId)
                .param("limit", limit + 1)
                .query(MAPPER).list();
    }

    public Optional<RankedClip> findById(long id) {
        return jdbc.sql(SELECT.formatted("c.id") + " WHERE c.id = :id")
                .param("id", id)
                .query(MAPPER).optional();
    }

    public List<Long> babIdsOf(long clipId) {
        return jdbc.sql("SELECT bab_id FROM clip_babs WHERE clip_id = :clipId ORDER BY bab_id")
                .param("clipId", clipId)
                .query(Long.class).list();
    }

    public long insert(long videoId, int startSec, Integer endSec, String title, String summary, String length,
                       boolean lengthManual, boolean published, Long createdBy) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO clips (video_id, start_sec, end_sec, title, summary, length, length_manual, is_published, created_by)
                        VALUES (:videoId, :startSec, :endSec, :title, :summary, :length, :lengthManual, :published, :createdBy)
                        RETURNING id
                        """)
                .param("videoId", videoId)
                .param("startSec", startSec)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("title", title)
                .param("summary", summary, java.sql.Types.VARCHAR)
                .param("length", length)
                .param("lengthManual", lengthManual)
                .param("published", published)
                .param("createdBy", createdBy, java.sql.Types.BIGINT)
                .query(Long.class).single());
    }

    public int update(long id, int startSec, Integer endSec, String title, String summary, String length,
                      boolean lengthManual, boolean published) {
        return Sql.write(() -> jdbc.sql("""
                        UPDATE clips
                        SET start_sec = :startSec, end_sec = :endSec, title = :title, summary = :summary,
                            length = :length, length_manual = :lengthManual, is_published = :published, updated_at = now()
                        WHERE id = :id
                        """)
                .param("id", id)
                .param("startSec", startSec)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("title", title)
                .param("summary", summary, java.sql.Types.VARCHAR)
                .param("length", length)
                .param("lengthManual", lengthManual)
                .param("published", published)
                .update());
    }

    /** The admin's length switch: picked by hand, so later changes of times keep it. */
    public int setLength(long id, String length) {
        return Sql.write(() -> jdbc.sql("UPDATE clips SET length = :length, length_manual = true, updated_at = now() WHERE id = :id")
                .param("id", id)
                .param("length", length)
                .update());
    }

    /** Shows or hides the clip everywhere users see it. Its abwab and its place in them are kept. */
    public int setPublished(long id, boolean published) {
        return Sql.write(() -> jdbc.sql("UPDATE clips SET is_published = :published, updated_at = now() WHERE id = :id")
                .param("id", id)
                .param("published", published)
                .update());
    }

    public int delete(long id) {
        return Sql.write(() -> jdbc.sql("DELETE FROM clips WHERE id = :id").param("id", id).update());
    }

    /** Adds the clip at the end of the bab. Does nothing if it is already there. */
    public void appendToBab(long clipId, long babId) {
        Sql.write(() -> jdbc.sql("""
                        INSERT INTO clip_babs (clip_id, bab_id, sort_order)
                        SELECT :clipId, :babId, COALESCE(MAX(sort_order), 0) + 1
                        FROM clip_babs WHERE bab_id = :babId
                        ON CONFLICT (clip_id, bab_id) DO NOTHING
                        """)
                .param("clipId", clipId)
                .param("babId", babId)
                .update());
    }

    /** Removes the clip from every bab not in {@code keepBabIds}. */
    public void unlinkFromOtherBabs(long clipId, Collection<Long> keepBabIds) {
        Sql.write(() -> jdbc.sql("DELETE FROM clip_babs WHERE clip_id = :clipId AND bab_id NOT IN (:keep)")
                .param("clipId", clipId)
                .param("keep", keepBabIds)
                .update());
    }

    public List<Long> clipIdsInBab(long babId) {
        return jdbc.sql("SELECT clip_id FROM clip_babs WHERE bab_id = :babId")
                .param("babId", babId)
                .query(Long.class).list();
    }

    /** Clips whose only bab is [babId]: deleting that bab would leave them in no bab at all. */
    public List<Long> clipIdsOnlyInBab(long babId) {
        return jdbc.sql("""
                        SELECT cb.clip_id FROM clip_babs cb
                        WHERE cb.bab_id = :babId
                          AND NOT EXISTS (SELECT 1 FROM clip_babs o WHERE o.clip_id = cb.clip_id AND o.bab_id <> :babId)
                        """)
                .param("babId", babId)
                .query(Long.class).list();
    }

    public void setSortOrder(long clipId, long babId, int sortOrder) {
        Sql.write(() -> jdbc.sql("UPDATE clip_babs SET sort_order = :sortOrder WHERE clip_id = :clipId AND bab_id = :babId")
                .param("sortOrder", sortOrder)
                .param("clipId", clipId)
                .param("babId", babId)
                .update());
    }
}
