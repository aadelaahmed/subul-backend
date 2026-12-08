package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.ClipPictureRepository;
import app.subul.application.catalog.StoredPicture;

@Repository
class JdbcClipPictureRepository implements ClipPictureRepository {

    private final JdbcClient jdbc;

    JdbcClipPictureRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StoredPicture> find(long clipId) {
        return jdbc.sql("SELECT image, width, height, updated_at FROM clip_pictures WHERE clip_id = :clipId")
                .param("clipId", clipId)
                .query((rs, n) -> new StoredPicture(rs.getBytes("image"), rs.getInt("width"), rs.getInt("height"),
                        Sql.timestamp(rs, "updated_at")))
                .optional();
    }

    @Override
    public void save(long clipId, byte[] jpeg, int width, int height, OffsetDateTime at) {
        Sql.write(() -> jdbc.sql("""
                        INSERT INTO clip_pictures (clip_id, image, width, height, updated_at)
                        VALUES (:clipId, :image, :width, :height, :at)
                        ON CONFLICT (clip_id) DO UPDATE
                        SET image = EXCLUDED.image, width = EXCLUDED.width, height = EXCLUDED.height,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("clipId", clipId)
                .param("image", jpeg)
                .param("width", width)
                .param("height", height)
                .param("at", at)
                .update());
    }

    @Override
    public boolean delete(long clipId) {
        return Sql.write(() -> jdbc.sql("DELETE FROM clip_pictures WHERE clip_id = :clipId")
                .param("clipId", clipId)
                .update()) > 0;
    }
}
