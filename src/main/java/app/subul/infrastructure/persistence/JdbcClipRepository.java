package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.ClipRepository;
import app.subul.application.shared.Cursor;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.LinkSites;
import app.subul.domain.catalog.LinkSites.Kind;
import app.subul.domain.catalog.OpenUrls;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.Thumbnails;

@Repository
class JdbcClipRepository implements ClipRepository {

    private final JdbcClient jdbc;

    JdbcClipRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * {@code m} is the clip's main link (its video link, else its audio link): its picture, title and source are the
     * clip's. {@code a} is the audio link, when there is one. {@code p} is the clip's own picture (only its date: the
     * image itself is read by {@link JdbcClipPictureRepository} when a phone asks for it).
     */
    private static final String SELECT = """
            SELECT c.id, c.title, c.summary, c.start_sec, c.end_sec, c.is_published, c.length, c.length_manual, c.use_video_picture,
                   c.video_id AS clip_video_id, c.audio_id AS clip_audio_id,
                   m.id AS main_id, m.platform, m.external_id, m.url AS main_url, m.title AS main_title,
                   m.channel_title, m.duration_sec, m.thumbnail_url, m.picture_at AS main_picture_at,
                   a.platform AS audio_platform, a.external_id AS audio_external_id, a.url AS audio_url,
                   a.duration_sec AS audio_duration_sec, a.thumbnail_url AS audio_thumbnail_url,
                   a.picture_at AS audio_picture_at,
                   s.id AS source_id, s.name AS source_name,
                   p.updated_at AS picture_at,
                   %s AS sort_key
            FROM clips c
            JOIN videos m ON m.id = COALESCE(c.video_id, c.audio_id)
            LEFT JOIN videos a ON a.id = c.audio_id
            LEFT JOIN sources s ON s.id = m.source_id
            LEFT JOIN clip_pictures p ON p.clip_id = c.id
            """;

    private static final RowMapper<RankedClip> MAPPER = (rs, n) -> {
        Long sourceId = Sql.nullableLong(rs, "source_id");
        Long videoId = Sql.nullableLong(rs, "clip_video_id");
        Long audioId = Sql.nullableLong(rs, "clip_audio_id");
        int start = rs.getInt("start_sec");
        String platform = rs.getString("platform");
        String externalId = rs.getString("external_id");
        List<ClipView.Link> links = new ArrayList<>();
        if (videoId != null) {
            links.add(link(Kind.VIDEO, platform, externalId, rs.getString("main_url"), start));
        }
        if (audioId != null) {
            links.add(link(Kind.AUDIO, rs.getString("audio_platform"), rs.getString("audio_external_id"),
                    rs.getString("audio_url"), start));
        }
        ClipView.Link main = links.get(0);
        // The main link's picture and length, else the audio link's (e.g. a Facebook video beside YouTube Music).
        String thumbnail = Thumbnails.forVideo(platform, externalId, rs.getString("thumbnail_url"),
                rs.getLong("main_id"), Sql.timestamp(rs, "main_picture_at"));
        Integer duration = Sql.nullableInt(rs, "duration_sec");
        if (videoId != null && audioId != null) {
            if (thumbnail == null) {
                thumbnail = Thumbnails.forVideo(rs.getString("audio_platform"), rs.getString("audio_external_id"),
                        rs.getString("audio_thumbnail_url"), audioId, Sql.timestamp(rs, "audio_picture_at"));
            }
            if (duration == null) {
                duration = Sql.nullableInt(rs, "audio_duration_sec");
            }
        }
        long id = rs.getLong("id");
        OffsetDateTime pictureAt = Sql.timestamp(rs, "picture_at");
        ClipView view = new ClipView(
                id,
                rs.getString("title"),
                rs.getString("summary"),
                start,
                Sql.nullableInt(rs, "end_sec"),
                main.openUrl(),
                main.opensAtStart(),
                rs.getString("length"),
                new ClipView.VideoInfo(rs.getLong("main_id"), platform, rs.getString("main_title"),
                        rs.getString("channel_title"), duration, thumbnail),
                sourceId == null ? null : new ClipView.SourceInfo(sourceId, rs.getString("source_name")),
                List.copyOf(links),
                rs.getBoolean("use_video_picture"),
                pictureAt == null ? null : ClipView.picturePath(id, pictureAt.toInstant().toEpochMilli()));
        return new RankedClip(view, rs.getLong("sort_key"), rs.getBoolean("is_published"), rs.getBoolean("length_manual"),
                videoId, audioId);
    };

    private static ClipView.Link link(Kind kind, String platform, String externalId, String storedUrl, int start) {
        return new ClipView.Link(kind.value(), LinkSites.siteName(platform, storedUrl, kind),
                OpenUrls.plain(platform, externalId, storedUrl, kind),
                OpenUrls.forLink(platform, externalId, storedUrl, start, kind),
                OpenUrls.opensAtStart(platform, storedUrl, start, kind));
    }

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
                        WHERE m.source_id = :sourceId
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

    public List<RankedClip> all() {
        return jdbc.sql(SELECT.formatted("c.id") + " ORDER BY c.id DESC").query(MAPPER).list();
    }

    public Map<Long, List<Long>> babIdsByClip() {
        Map<Long, List<Long>> out = new LinkedHashMap<>();
        jdbc.sql("SELECT clip_id, bab_id FROM clip_babs ORDER BY clip_id, bab_id")
                .query((java.sql.ResultSet rs) -> {
                    out.computeIfAbsent(rs.getLong("clip_id"), k -> new ArrayList<>()).add(rs.getLong("bab_id"));
                });
        return out;
    }

    public long insert(Long videoId, Long audioId, int startSec, Integer endSec, String title, String summary,
                       String length, boolean lengthManual, boolean published, Long createdBy) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO clips (video_id, audio_id, start_sec, end_sec, title, summary, length, length_manual,
                                           is_published, created_by)
                        VALUES (:videoId, :audioId, :startSec, :endSec, :title, :summary, :length, :lengthManual,
                                :published, :createdBy)
                        RETURNING id
                        """)
                .param("videoId", videoId, java.sql.Types.BIGINT)
                .param("audioId", audioId, java.sql.Types.BIGINT)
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

    public int update(long id, Long videoId, Long audioId, int startSec, Integer endSec, String title, String summary,
                      String length, boolean lengthManual, boolean published) {
        return Sql.write(() -> jdbc.sql("""
                        UPDATE clips
                        SET video_id = :videoId, audio_id = :audioId,
                            start_sec = :startSec, end_sec = :endSec, title = :title, summary = :summary,
                            length = :length, length_manual = :lengthManual, is_published = :published, updated_at = now()
                        WHERE id = :id
                        """)
                .param("id", id)
                .param("videoId", videoId, java.sql.Types.BIGINT)
                .param("audioId", audioId, java.sql.Types.BIGINT)
                .param("startSec", startSec)
                .param("endSec", endSec, java.sql.Types.INTEGER)
                .param("title", title)
                .param("summary", summary, java.sql.Types.VARCHAR)
                .param("length", length)
                .param("lengthManual", lengthManual)
                .param("published", published)
                .update());
    }

    public int setLinks(long id, Long videoId, Long audioId) {
        return Sql.write(() -> jdbc.sql("UPDATE clips SET video_id = :videoId, audio_id = :audioId, updated_at = now() WHERE id = :id")
                .param("id", id)
                .param("videoId", videoId, java.sql.Types.BIGINT)
                .param("audioId", audioId, java.sql.Types.BIGINT)
                .update());
    }

    public int setUseVideoPicture(long id, boolean useVideoPicture) {
        return Sql.write(() -> jdbc.sql("UPDATE clips SET use_video_picture = :use, updated_at = now() WHERE id = :id")
                .param("id", id)
                .param("use", useVideoPicture)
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

    public List<Long> clipIdsOnlyIn(java.util.Collection<Long> babIds) {
        if (babIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT DISTINCT cb.clip_id FROM clip_babs cb
                        WHERE cb.bab_id IN (:babIds)
                          AND NOT EXISTS (SELECT 1 FROM clip_babs o WHERE o.clip_id = cb.clip_id AND o.bab_id NOT IN (:babIds))
                        ORDER BY cb.clip_id
                        """)
                .param("babIds", babIds)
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
