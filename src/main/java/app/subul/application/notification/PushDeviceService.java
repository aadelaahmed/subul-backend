package app.subul.application.notification;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Set;

import org.springframework.stereotype.Service;

import app.subul.domain.DomainException;

/**
 * A signed-in phone that keeps «تنبيهات حسابي» on registers its Firebase token (NEXT-TASKS N19); it unregisters when the
 * switch goes off or the user signs out. Deleting the account deletes its tokens (the table cascades).
 */
@Service
public class PushDeviceService {

    static final Set<String> PLATFORMS = Set.of("android", "ios");

    private final PushDeviceRepository devices;
    private final Clock clock;

    public PushDeviceService(PushDeviceRepository devices, Clock clock) {
        this.devices = devices;
        this.clock = clock;
    }

    public void register(long userId, String token, String platform) {
        String t = token == null ? "" : token.strip();
        if (t.isEmpty() || t.length() > 4096) {
            throw DomainException.invalid("token", "A Firebase token is needed");
        }
        String p = platform == null ? "" : platform.strip().toLowerCase(java.util.Locale.ROOT);
        if (!PLATFORMS.contains(p)) {
            throw DomainException.invalid("platform", "platform must be android or ios");
        }
        devices.save(userId, t, p, OffsetDateTime.now(clock));
    }

    public void unregister(long userId, String token) {
        if (token != null && !token.isBlank()) {
            devices.delete(userId, token.strip());
        }
    }
}
