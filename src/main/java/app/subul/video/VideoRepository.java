package app.subul.video;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.common.Sql;

@Repository
public class VideoRepository {

    private final JdbcClient jdbc;

    public VideoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record VideoRow(long id, String platform, String externalId, String url, String title,
                           String channelTitle, Integer durationSec, String thumbnailUrl, Long sourceId,
                           OffsetDateTime fetchedAt) {
    }

    private static final RowMapper<VideoRow> MAPPER = (rs, n) -> new VideoRow(
            rs.getLong("id"), rs.getString("platform"), rs.getString("external_id"), rs.getString("url"),
            rs.getString("title"), rs.getString("channel_title"), Sql.nullableInt(rs, "duration_sec"),
            Thumbnails.forVideo(rs.getString("platform"), rs.getString("external_id"), rs.getString("thumbnail_url")),
            Sql.nullableLong(rs, "source_id"), Sql.timestamp(rs, "fetched_at"));

    public Optional<VideoRow> findById(long id) {
        return jdbc.sql("SELECT * FROM videos WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public Optional<VideoRow> findByRef(String platform, String externalId) {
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
    public VideoRow upsert(VideoRef ref, YouTubeClient.Metadata meta, Long sourceId, OffsetDateTime now) {
        return jdbc.sql("""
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
                .query(MAPPER).single();
    }

    /** Lets an admin fill in a title when there is no YouTube metadata (no API key, or other sites). */
    public void setTitleIfMissing(long id, String title) {
        jdbc.sql("UPDATE videos SET title = :title WHERE id = :id AND title IS NULL")
                .param("title", title).param("id", id).update();
    }
}
