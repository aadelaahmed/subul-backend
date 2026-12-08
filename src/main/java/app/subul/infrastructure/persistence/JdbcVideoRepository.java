package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.VideoRepository;
import app.subul.domain.catalog.Thumbnails;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoMetadata;
import app.subul.domain.catalog.VideoRef;

@Repository
class JdbcVideoRepository implements VideoRepository {

    private final JdbcClient jdbc;

    JdbcVideoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Video> MAPPER = (rs, n) -> new Video(
            rs.getLong("id"), rs.getString("platform"), rs.getString("external_id"), rs.getString("url"),
            rs.getString("title"), rs.getString("channel_title"), Sql.nullableInt(rs, "duration_sec"),
            Thumbnails.forVideo(rs.getString("platform"), rs.getString("external_id"), rs.getString("thumbnail_url"),
                    rs.getLong("id"), Sql.timestamp(rs, "picture_at")),
            Sql.nullableLong(rs, "source_id"), Sql.timestamp(rs, "fetched_at"));

    public Optional<Video> findById(long id) {
        return jdbc.sql("SELECT * FROM videos WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public Optional<Video> findByRef(String platform, String externalId) {
        return jdbc.sql("SELECT * FROM videos WHERE platform = :platform AND external_id = :externalId")
                .param("platform", platform)
                .param("externalId", externalId)
                .query(MAPPER).optional();
    }

    /**
     * Inserts the video, or refreshes the existing row for the same (platform, external_id).
     * Metadata only overwrites when we actually got new values, and source_id only when one is given,
     * so a later call without metadata never erases what we already know.
     */
    public Video upsert(VideoRef ref, VideoMetadata meta, Long sourceId, OffsetDateTime now) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO videos (platform, external_id, url, title, channel_title, duration_sec,
                                            thumbnail_url, source_id, fetched_at)
                        VALUES (:platform, :externalId, :url, :title, :channelTitle, :durationSec,
                                :thumbnailUrl, :sourceId, :fetchedAt)
                        ON CONFLICT (platform, external_id) DO UPDATE SET
                            title         = COALESCE(EXCLUDED.title, videos.title),
                            channel_title = COALESCE(EXCLUDED.channel_title, videos.channel_title),
                            duration_sec  = COALESCE(EXCLUDED.duration_sec, videos.duration_sec),
                            thumbnail_url = COALESCE(EXCLUDED.thumbnail_url, videos.thumbnail_url),
                            source_id     = COALESCE(EXCLUDED.source_id, videos.source_id),
                            fetched_at    = COALESCE(EXCLUDED.fetched_at, videos.fetched_at)
                        RETURNING *
                        """)
                .param("platform", ref.platform())
                .param("externalId", ref.externalId())
                .param("url", ref.canonicalUrl())
                .param("title", meta == null ? null : meta.title(), java.sql.Types.VARCHAR)
                .param("channelTitle", meta == null ? null : meta.channelTitle(), java.sql.Types.VARCHAR)
                .param("durationSec", meta == null ? null : meta.durationSec(), java.sql.Types.INTEGER)
                .param("thumbnailUrl", meta == null ? null : meta.thumbnailUrl(), java.sql.Types.VARCHAR)
                .param("sourceId", sourceId, java.sql.Types.BIGINT)
                .param("fetchedAt", meta == null ? null : now, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .query(MAPPER).single());
    }

    public java.util.List<Video> findByKeys(java.util.Collection<String> keys) {
        if (keys.isEmpty()) {
            return java.util.List.of();
        }
        return jdbc.sql("SELECT * FROM videos WHERE platform || ':' || external_id IN (:keys)")
                .param("keys", keys)
                .query(MAPPER).list();
    }

    /** Lets an admin fill in a title when there is no YouTube metadata (no API key, or other sites). */
    public void setTitleIfMissing(long id, String title) {
        Sql.write(() -> jdbc.sql("UPDATE videos SET title = :title WHERE id = :id AND title IS NULL")
                .param("title", title).param("id", id).update());
    }
}
