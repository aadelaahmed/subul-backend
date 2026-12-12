package app.subul.application.notification;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

/** Port: the phones that get personal notifications (V12 {@code push_devices}). Implemented by {@code infrastructure.persistence}. */
public interface PushDeviceRepository {

    /** The token now belongs to this account (the last one signed in on that phone). */
    void save(long userId, String token, String platform, OffsetDateTime now);

    /** Only this account's own row: one user can't unregister another's phone. */
    void delete(long userId, String token);

    /** Tokens Firebase says no longer exist. */
    void deleteTokens(Collection<String> tokens);

    List<String> tokensOf(long userId);

    /** Every admin's phones. */
    List<String> adminTokens();
}
