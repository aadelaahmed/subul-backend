package app.subul.application.broadcast;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.broadcasts}: at most {@code maxPerDay} broadcasts in any 24 hours (env {@code SUBUL_BROADCASTS_PER_DAY}),
 * so a slip of the finger can't flood everyone's phone; the newest one shows in the app for {@code showFor} (env
 * {@code SUBUL_BROADCAST_SHOW_FOR}).
 */
@ConfigurationProperties("app.broadcasts")
public record BroadcastSettings(@DefaultValue("5") int maxPerDay, @DefaultValue("7d") Duration showFor) {
}
