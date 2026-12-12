package app.subul.infrastructure.push;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.push} (NEXT-TASKS N18): the Firebase service account that may send notifications, either as a file
 * ({@code credentialsFile}, env {@code SUBUL_FCM_CREDENTIALS_FILE}: on the laptop) or as the JSON itself
 * ({@code credentials}, env {@code SUBUL_FCM_CREDENTIALS}: on Render, as a secret value). Neither set: push is off and
 * broadcasts only show in the app. {@code topic} (env {@code SUBUL_FCM_TOPIC}): the topic every phone listens to; the
 * dev profile uses {@code all-dev}, as do debug builds of the app, so test broadcasts never reach real users.
 */
@ConfigurationProperties("app.push")
public record PushProperties(String credentialsFile, String credentials, @DefaultValue("all") String topic) {
}
