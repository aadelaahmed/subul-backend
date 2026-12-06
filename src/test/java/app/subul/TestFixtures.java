package app.subul;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.Duration;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import app.subul.application.submission.SubmissionSettings;
import app.subul.domain.DomainException;
import app.subul.infrastructure.auth.AuthProperties;

/** Shared builders for unit tests. */
public final class TestFixtures {

    public static final String SECRET = "unit-test-secret-0123456789abcdef-xyz";

    private TestFixtures() {
    }

    /** Token settings with our test secret and no Google/Apple apps. */
    public static AuthProperties authProperties() {
        return authProperties(SECRET);
    }

    public static AuthProperties authProperties(String secret) {
        return new AuthProperties(secret, Duration.ofDays(14), List.of(), List.of());
    }

    /** A week to review, {@code maxPerDay} suggestions a day. */
    public static SubmissionSettings submissionSettings(int maxPerDay) {
        return new SubmissionSettings(Duration.ofDays(7), maxPerDay);
    }

    /** Asserts the call throws a {@link DomainException} for this reason, and returns it. */
    public static DomainException assertDomainError(ThrowingCallable call, DomainException.Reason reason) {
        Throwable thrown = catchThrowable(call);
        assertThat(thrown).isInstanceOf(DomainException.class);
        DomainException e = (DomainException) thrown;
        assertThat(e.reason()).as(e.getMessage()).isEqualTo(reason);
        return e;
    }
}
