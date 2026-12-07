package app.subul.infrastructure.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.account.UserRepository;
import app.subul.domain.account.User;

@Repository
class JdbcUserRepository implements UserRepository {

    private final JdbcClient jdbc;

    JdbcUserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<User> MAPPER = (rs, n) -> new User(
            rs.getLong("id"), rs.getString("provider"), rs.getString("display_name"), rs.getString("email"),
            rs.getString("role"));

    /**
     * Creates the user on first sign-in, or refreshes name/email and last_login_at afterwards.
     * {@code promoteToAdmin} can only raise the role, never lower it: demoting is a deliberate DB change.
     */
    public User upsertOnLogin(String provider, String subject, String displayName, String email,
                                 boolean promoteToAdmin) {
        return Sql.write(() -> jdbc.sql("""
                        INSERT INTO users (provider, provider_sub, display_name, email, role)
                        VALUES (:provider, :sub, :displayName, :email, :role)
                        ON CONFLICT (provider, provider_sub) DO UPDATE SET
                            display_name  = COALESCE(EXCLUDED.display_name, users.display_name),
                            email         = COALESCE(EXCLUDED.email, users.email),
                            role          = CASE WHEN EXCLUDED.role = 'admin' THEN 'admin' ELSE users.role END,
                            last_login_at = now()
                        RETURNING id, provider, display_name, email, role
                        """)
                .param("provider", provider)
                .param("sub", subject)
                .param("displayName", displayName, java.sql.Types.VARCHAR)
                .param("email", email, java.sql.Types.VARCHAR)
                .param("role", promoteToAdmin ? "admin" : "user")
                .query(MAPPER).single());
    }

    public Optional<User> findById(long id) {
        return jdbc.sql("SELECT id, provider, display_name, email, role FROM users WHERE id = :id")
                .param("id", id)
                .query(MAPPER).optional();
    }

    /**
     * Deletes the user. Their suggestions go with them (ON DELETE CASCADE); clips they made or that were
     * accepted from their suggestions stay, no longer linked to anyone. Returns the number of rows removed.
     */
    public int delete(long id) {
        return Sql.write(() -> jdbc.sql("DELETE FROM users WHERE id = :id").param("id", id).update());
    }
}
