package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.broadcast.BroadcastRepository;
import app.subul.domain.broadcast.Broadcast;

/** The admin's broadcasts (V11), with the title of the clip each one opens. */
@Repository
class JdbcBroadcastRepository implements BroadcastRepository {

    private static final String SELECT = """
            SELECT b.*, c.title AS clip_title
            FROM broadcasts b
            LEFT JOIN clips c ON c.id = b.clip_id
            """;

    private static final RowMapper<Broadcast> MAPPER = (rs, n) -> new Broadcast(
            rs.getLong("id"), rs.getString("title"), rs.getString("body"), Sql.nullableLong(rs, "clip_id"),
            rs.getString("clip_title"), Sql.timestamp(rs, "sent_at"), rs.getBoolean("pushed"),
            rs.getString("push_error"));

    private final JdbcClient jdbc;

    JdbcBroadcastRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long insert(String title, String body, Long clipId, Long sentBy, OffsetDateTime sentAt) {
        return jdbc.sql("""
                        INSERT INTO broadcasts (title, body, clip_id, sent_by, sent_at)
                        VALUES (:title, :body, :clipId, :sentBy, :sentAt)
                        RETURNING id
                        """)
                .param("title", title)
                .param("body", body)
                .param("clipId", clipId, java.sql.Types.BIGINT)
                .param("sentBy", sentBy, java.sql.Types.BIGINT)
                .param("sentAt", sentAt)
                .query(Long.class)
                .single();
    }

    @Override
    public void markPushed(long id, boolean pushed, String error) {
        jdbc.sql("UPDATE broadcasts SET pushed = :pushed, push_error = :error WHERE id = :id")
                .param("pushed", pushed)
                .param("error", error, java.sql.Types.VARCHAR)
                .param("id", id)
                .update();
    }

    @Override
    public Optional<Broadcast> findById(long id) {
        return jdbc.sql(SELECT + " WHERE b.id = :id").param("id", id).query(MAPPER).optional();
    }

    @Override
    public List<Broadcast> recent(int limit) {
        return jdbc.sql(SELECT + " ORDER BY b.sent_at DESC, b.id DESC LIMIT :limit")
                .param("limit", limit)
                .query(MAPPER)
                .list();
    }

    @Override
    public int countSince(OffsetDateTime since) {
        return jdbc.sql("SELECT COUNT(*) FROM broadcasts WHERE sent_at >= :since")
                .param("since", since)
                .query(Integer.class)
                .single();
    }

    @Override
    public Optional<Broadcast> latestSince(OffsetDateTime since) {
        return jdbc.sql(SELECT + " WHERE b.sent_at >= :since ORDER BY b.sent_at DESC, b.id DESC LIMIT 1")
                .param("since", since)
                .query(MAPPER)
                .optional();
    }
}
