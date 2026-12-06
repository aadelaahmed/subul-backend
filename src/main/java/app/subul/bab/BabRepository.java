package app.subul.bab;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BabRepository {

    private final JdbcClient jdbc;

    public BabRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A bab with how many published clips it has, and how many of those are short and medium. */
    public record BabRow(long id, String slug, String name, String description, int sortOrder,
                         boolean published, int clipCount, int shortCount, int mediumCount) {
    }

    private static final RowMapper<BabRow> MAPPER = (rs, n) -> new BabRow(
            rs.getLong("id"), rs.getString("slug"), rs.getString("name"), rs.getString("description"),
            rs.getInt("sort_order"), rs.getBoolean("is_published"), rs.getInt("clip_count"),
            rs.getInt("short_count"), rs.getInt("medium_count"));

    private static final String SELECT_WITH_COUNT = """
            SELECT b.id, b.slug, b.name, b.description, b.sort_order, b.is_published,
                   COUNT(c.id) AS clip_count,
                   COUNT(c.id) FILTER (WHERE c.length = 'short') AS short_count,
                   COUNT(c.id) FILTER (WHERE c.length = 'medium') AS medium_count
            FROM babs b
            LEFT JOIN clip_babs cb ON cb.bab_id = b.id
            LEFT JOIN clips c ON c.id = cb.clip_id AND c.is_published
            """;

    /** The home screen: published abwab in the admin's order. */
    public List<BabRow> findPublished() {
        return jdbc.sql(SELECT_WITH_COUNT + """
                        WHERE b.is_published
                        GROUP BY b.id
                        ORDER BY b.sort_order, b.id
                        """)
                .query(MAPPER).list();
    }

    public List<BabRow> findAll() {
        return jdbc.sql(SELECT_WITH_COUNT + " GROUP BY b.id ORDER BY b.sort_order, b.id")
                .query(MAPPER).list();
    }

    public Optional<BabRow> findBySlug(String slug) {
        return jdbc.sql(SELECT_WITH_COUNT + " WHERE b.slug = :slug GROUP BY b.id")
                .param("slug", slug)
                .query(MAPPER).optional();
    }

    public Optional<BabRow> findById(long id) {
        return jdbc.sql(SELECT_WITH_COUNT + " WHERE b.id = :id GROUP BY b.id")
                .param("id", id)
                .query(MAPPER).optional();
    }

    /** How many of the given ids exist; used to reject unknown bab ids with a clear 400. */
    public int countExisting(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        return jdbc.sql("SELECT COUNT(*) FROM babs WHERE id IN (:ids)")
                .param("ids", ids)
                .query(Integer.class).single();
    }

    public long insert(String slug, String name, String description, int sortOrder, boolean published) {
        return jdbc.sql("""
                        INSERT INTO babs (slug, name, description, sort_order, is_published)
                        VALUES (:slug, :name, :description, :sortOrder, :published)
                        RETURNING id
                        """)
                .param("slug", slug)
                .param("name", name)
                .param("description", description, java.sql.Types.VARCHAR)
                .param("sortOrder", sortOrder)
                .param("published", published)
                .query(Long.class).single();
    }

    public int update(long id, String slug, String name, String description, int sortOrder, boolean published) {
        return jdbc.sql("""
                        UPDATE babs
                        SET slug = :slug, name = :name, description = :description, sort_order = :sortOrder,
                            is_published = :published, updated_at = now()
                        WHERE id = :id
                        """)
                .param("id", id)
                .param("slug", slug)
                .param("name", name)
                .param("description", description, java.sql.Types.VARCHAR)
                .param("sortOrder", sortOrder)
                .param("published", published)
                .update();
    }

    public int delete(long id) {
        return jdbc.sql("DELETE FROM babs WHERE id = :id").param("id", id).update();
    }
}
