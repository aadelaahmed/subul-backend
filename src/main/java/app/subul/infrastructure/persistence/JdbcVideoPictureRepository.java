package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.StoredPicture;
import app.subul.application.catalog.VideoPictureRepository;

@Repository
class JdbcVideoPictureRepository implements VideoPictureRepository {

    private final JdbcClient jdbc;

    JdbcVideoPictureRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StoredPicture> find(long videoId) {
        return jdbc.sql("SELECT image, width, height, updated_at FROM video_pictures WHERE video_id = :videoId")
                .param("videoId", videoId)
                .query((rs, n) -> new StoredPicture(rs.getBytes("image"), rs.getInt("width"), rs.getInt("height"),
                        Sql.timestamp(rs, "updated_at")))
                .optional();
    }

    /**
     * The host is matched on the stored url (links are stored canonical: https://www.tiktok.com/..., vm.tiktok.com
     * short links as they came), the host or any subdomain of it.
     */
    @Override
    public List<Wanted> wanted(List<String> hosts, int maxTries, OffsetDateTime retryBefore, int limit) {
        String hostPattern = "^https?://([^/?#]*\\.)?("
                + hosts.stream().map(host -> host.replace(".", "\\.")).collect(Collectors.joining("|"))
                + ")(:[0-9]+)?([/?#]|$)";
        return jdbc.sql("""
                        SELECT v.id, v.url FROM videos v
                        WHERE v.picture_at IS NULL
                          AND v.thumbnail_url IS NULL
                          AND v.picture_tries < :maxTries
                          AND (v.picture_tried_at IS NULL OR v.picture_tried_at < :retryBefore)
                          AND v.url ~* :hostPattern
                          AND EXISTS (SELECT 1 FROM clips c WHERE c.video_id = v.id OR c.audio_id = v.id)
                        ORDER BY v.picture_tried_at NULLS FIRST, v.id
                        LIMIT :limit
                        """)
                .param("maxTries", maxTries)
                .param("retryBefore", retryBefore)
                .param("hostPattern", hostPattern)
                .param("limit", limit)
                .query((rs, n) -> new Wanted(rs.getLong("id"), rs.getString("url")))
                .list();
    }

    /** One statement, so the picture and videos.picture_at are saved together or not at all. */
    @Override
    public void save(long videoId, byte[] jpeg, int width, int height, OffsetDateTime at) {
        Sql.write(() -> jdbc.sql("""
                        WITH saved AS (
                            INSERT INTO video_pictures (video_id, image, width, height, updated_at)
                            VALUES (:videoId, :image, :width, :height, :at)
                            ON CONFLICT (video_id) DO UPDATE
                            SET image = EXCLUDED.image, width = EXCLUDED.width, height = EXCLUDED.height,
                                updated_at = EXCLUDED.updated_at
                            RETURNING video_id
                        )
                        UPDATE videos SET picture_at = :at, picture_tried_at = :at
                        WHERE id IN (SELECT video_id FROM saved)
                        """)
                .param("videoId", videoId)
                .param("image", jpeg)
                .param("width", width)
                .param("height", height)
                .param("at", at)
                .update());
    }

    @Override
    public void markTried(long videoId, OffsetDateTime at) {
        Sql.write(() -> jdbc.sql("""
                        UPDATE videos SET picture_tries = picture_tries + 1, picture_tried_at = :at WHERE id = :videoId
                        """)
                .param("videoId", videoId)
                .param("at", at)
                .update());
    }
}
