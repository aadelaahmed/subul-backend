package app.subul.web.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class TokenBucketsTest {

    /** A clock the test moves by hand. */
    static final class TestClock extends Clock {

        Instant now = Instant.parse("2026-12-05T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final TestClock clock = new TestClock();

    @Test
    void aBurstIsAllowedThenTheNextRequestWaits() {
        TokenBuckets buckets = new TokenBuckets(3, 6, clock);  // 6 a minute = one every 10 s

        assertThat(buckets.take("1.2.3.4")).isZero();
        assertThat(buckets.take("1.2.3.4")).isZero();
        assertThat(buckets.take("1.2.3.4")).isZero();
        assertThat(buckets.take("1.2.3.4")).isEqualTo(10);
    }

    @Test
    void tokensComeBackAtTheConfiguredRateAndNeverAboveTheBurst() {
        TokenBuckets buckets = new TokenBuckets(2, 6, clock);
        buckets.take("a");
        buckets.take("a");
        assertThat(buckets.take("a")).isEqualTo(10);

        clock.advance(Duration.ofSeconds(4));
        assertThat(buckets.take("a")).isEqualTo(6);  // still short: 6 s to go

        clock.advance(Duration.ofSeconds(6));
        assertThat(buckets.take("a")).isZero();
        assertThat(buckets.take("a")).isEqualTo(10);

        clock.advance(Duration.ofHours(1));          // a long pause refills to the burst, not beyond
        assertThat(buckets.take("a")).isZero();
        assertThat(buckets.take("a")).isZero();
        assertThat(buckets.take("a")).isPositive();
    }

    @Test
    void eachAddressHasItsOwnBucket() {
        TokenBuckets buckets = new TokenBuckets(1, 1, clock);

        assertThat(buckets.take("10.0.0.1")).isZero();
        assertThat(buckets.take("10.0.0.1")).isEqualTo(60);
        assertThat(buckets.take("10.0.0.2")).isZero();
    }

    @Test
    void quietAddressesAreDroppedOnceThereAreMany() {
        TokenBuckets buckets = new TokenBuckets(1, 60, clock);
        for (int i = 0; i <= TokenBuckets.PURGE_ABOVE; i++) {
            buckets.take("addr-" + i);
        }
        assertThat(buckets.size()).isEqualTo(TokenBuckets.PURGE_ABOVE + 1);

        clock.advance(Duration.ofSeconds(2));         // every bucket is full again
        buckets.take("one-more");

        assertThat(buckets.size()).isEqualTo(1);
    }
}
