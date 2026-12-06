package app.subul.application.submission;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code app.submissions.*}: how long a suggestion waits for review, and how many a user may send a day. */
@ConfigurationProperties("app.submissions")
public record SubmissionSettings(
        @DefaultValue("7d") Duration reviewWindow,
        @DefaultValue("20") int maxPerDay) {
}
