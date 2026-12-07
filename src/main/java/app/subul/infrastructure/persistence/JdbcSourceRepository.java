package app.subul.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.catalog.SourceRepository;
import app.subul.domain.catalog.Source;

@Repository
class JdbcSourceRepository implements SourceRepository {

    private final JdbcClient jdbc;

    JdbcSourceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Source> MAPPER = (rs, n) -> new Source(
            rs.getLong("id"), rs.getString("name"), rs.getString("url"), rs.getString("image_url"),
            rs.getString("description"));

    public List<Source> findAll() {
        return jdbc.sql("SELECT * FROM sources ORDER BY name, id").query(MAPPER).list();
    }

    public Optional<Source> findById(long id) {
        return jdbc.sql("SELECT * FROM sources WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public long insert(String name, String url, String imageUrl, String description) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO sources (name, url, image_url, description)
                        VALUES (:name, :url, :imageUrl, :description)
                        RETURNING id
                        """)
                .param("name", name)
                .param("url", url, java.sql.Types.VARCHAR)
                .param("imageUrl", imageUrl, java.sql.Types.VARCHAR)
                .param("description", description, java.sql.Types.VARCHAR)
                .query(Long.class).single());
    }

    public int update(long id, String name, String url, String imageUrl, String description) {
        return Sql.write(() -> jdbc.sql("""
                        UPDATE sources SET name = :name, url = :url, image_url = :imageUrl, description = :description
                        WHERE id = :id
                        """)
                .param("id", id)
                .param("name", name)
                .param("url", url, java.sql.Types.VARCHAR)
                .param("imageUrl", imageUrl, java.sql.Types.VARCHAR)
                .param("description", description, java.sql.Types.VARCHAR)
                .update());
    }

    /** Videos keep existing; their source_id becomes null (ON DELETE SET NULL). */
    public int delete(long id) {
        return Sql.write(() -> jdbc.sql("DELETE FROM sources WHERE id = :id").param("id", id).update());
    }
}
