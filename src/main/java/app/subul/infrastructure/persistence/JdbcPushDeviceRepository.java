package app.subul.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.subul.application.notification.PushDeviceRepository;

/** The phones that get personal notifications (V12). */
@Repository
class JdbcPushDeviceRepository implements PushDeviceRepository {

    private final JdbcClient jdbc;

    JdbcPushDeviceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(long userId, String token, String platform, OffsetDateTime now) {
        jdbc.sql("""
                        INSERT INTO push_devices (token, user_id, platform, updated_at)
                        VALUES (:token, :userId, :platform, :now)
                        ON CONFLICT (token) DO UPDATE
                            SET user_id = EXCLUDED.user_id, platform = EXCLUDED.platform, updated_at = EXCLUDED.updated_at
                        """)
                .param("token", token)
                .param("userId", userId)
                .param("platform", platform)
                .param("now", now)
                .update();
    }

    @Override
    public void delete(long userId, String token) {
        jdbc.sql("DELETE FROM push_devices WHERE token = :token AND user_id = :userId")
                .param("token", token)
                .param("userId", userId)
                .update();
    }

    @Override
    public void deleteTokens(Collection<String> tokens) {
        if (tokens.isEmpty()) {
            return;
        }
        jdbc.sql("DELETE FROM push_devices WHERE token IN (:tokens)").param("tokens", tokens).update();
    }

    @Override
    public List<String> tokensOf(long userId) {
        return jdbc.sql("SELECT token FROM push_devices WHERE user_id = :userId ORDER BY updated_at DESC")
                .param("userId", userId)
                .query(String.class)
                .list();
    }

    @Override
    public List<String> adminTokens() {
        return jdbc.sql("""
                        SELECT d.token FROM push_devices d JOIN users u ON u.id = d.user_id
                        WHERE lower(u.role) = 'admin'
                        ORDER BY d.updated_at DESC
                        """)
                .query(String.class)
                .list();
    }
}
