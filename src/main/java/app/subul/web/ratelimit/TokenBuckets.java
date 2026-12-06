package app.subul.web.ratelimit;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One token bucket per key (a client address), kept in memory.
 * <p>
 * A bucket starts full with {@code burst} tokens and refills continuously at {@code perMinute}. Each
 * request takes one token; with none left it must wait. Memory stays bounded: once there are more than
 * {@link #PURGE_ABOVE} buckets, the full ones (addresses that went quiet) are dropped, and if that is
 * not enough the whole map is cleared, which only makes the limit more lenient for a moment.
 * <p>
 * In memory means per server instance and reset on restart; Subul runs one instance.
 */
final class TokenBuckets {

    static final int PURGE_ABOVE = 10_000;
    static final int HARD_CAP = 100_000;

    /** Whole numbers only: one token is {@link #UNIT} units, and each millisecond adds {@code perMinute} units. */
    private static final long UNIT = 60_000;

    private final long capacity;
    private final long unitsPerMilli;
    private final Clock clock;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    TokenBuckets(int burst, int perMinute, Clock clock) {
        this.capacity = burst * UNIT;
        this.unitsPerMilli = perMinute;
        this.clock = clock;
    }

    /**
     * Takes one token for {@code key}.
     *
     * @return 0 when the request may go ahead, otherwise how many whole seconds (at least 1) until the
     *         next token, for a {@code Retry-After} header
     */
    long take(String key) {
        long now = clock.millis();
        if (buckets.size() > PURGE_ABOVE) {
            purge(now);
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(capacity, now));
        synchronized (bucket) {
            bucket.refill(now, capacity, unitsPerMilli);
            if (bucket.units >= UNIT) {
                bucket.units -= UNIT;
                return 0;
            }
            long millisToNext = ceilDiv(UNIT - bucket.units, unitsPerMilli);
            return Math.max(1, ceilDiv(millisToNext, 1000));
        }
    }

    int size() {
        return buckets.size();
    }

    private void purge(long now) {
        buckets.values().removeIf(bucket -> {
            synchronized (bucket) {
                bucket.refill(now, capacity, unitsPerMilli);
                return bucket.units >= capacity;
            }
        });
        if (buckets.size() > HARD_CAP) {
            buckets.clear();
        }
    }

    private static long ceilDiv(long a, long b) {
        return (a + b - 1) / b;
    }

    private static final class Bucket {

        long units;
        long lastMillis;

        Bucket(long units, long now) {
            this.units = units;
            this.lastMillis = now;
        }

        void refill(long now, long capacity, long unitsPerMilli) {
            if (now > lastMillis) {
                // Capped first, so a bucket idle for years cannot overflow.
                long elapsed = Math.min(now - lastMillis, capacity);
                units = Math.min(capacity, units + elapsed * unitsPerMilli);
                lastMillis = now;
            }
        }
    }
}
