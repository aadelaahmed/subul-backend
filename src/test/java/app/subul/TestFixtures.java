package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.http.HttpStatus;

import app.subul.common.ApiException;
import app.subul.config.AppProperties;

import static org.assertj.core.api.Assertions.catchThrowable;

/** Shared builders for unit tests. */
public final class TestFixtures {

    public static final String SECRET = "unit-test-secret-0123456789abcdef-xyz";

    private TestFixtures() {
    }

    public static AppProperties props() {
        return props(SECRET, 20, null);
    }

    public static AppProperties props(String secret, int maxPerDay, String youtubeKey) {
        return props(secret, maxPerDay, youtubeKey, List.of());
    }

    /** With {@code app.videos.allowed-hosts} set (empty = any site). */
    public static AppProperties props(String secret, int maxPerDay, String youtubeKey, List<String> allowedHosts) {
        return new AppProperties(
                new AppProperties.Auth(secret, Duration.ofDays(14), List.of(), List.of(), List.of(), false),
                new AppProperties.Submissions(Duration.ofDays(7), maxPerDay),
                new AppProperties.YouTube(youtubeKey),
                new AppProperties.Videos(allowedHosts));
    }

    /** Asserts the call throws an {@link ApiException} with this HTTP status, and returns it. */
    public static ApiException assertApiError(ThrowingCallable call, HttpStatus status) {
        Throwable thrown = catchThrowable(call);
        assertThat(thrown).isInstanceOf(ApiException.class);
        ApiException e = (ApiException) thrown;
        assertThat(e.status()).as(e.getMessage()).isEqualTo(status);
        return e;
    }
}
