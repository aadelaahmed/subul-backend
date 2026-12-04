package app.subul.reminder;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.TreeSet;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The reminders the app schedules on the phone ({@code app.reminders.*}). The app asks for them at
 * {@code GET /api/v1/reminders}, so the wording, days and time change with a server setting, not an app
 * release. Each user can still switch a reminder off or move it to another time on their phone.
 * <p>
 * {@code days} are ISO day numbers: 1 = Monday ... 7 = Sunday (Dart's {@code DateTime.weekday} uses the
 * same numbers). {@code time} is "HH:mm" in the phone's own time zone.
 */
@ConfigurationProperties("app.reminders")
public record ReminderProperties(Reminder daily, Reminder suggest) {

    public ReminderProperties {
        daily = daily == null ? Reminder.off() : daily;
        suggest = suggest == null ? Reminder.off() : suggest;
    }

    /**
     * One reminder. {@code babSlug} is only used by the daily one: tapping it opens the next clip of that
     * bab (if the bab is missing or unpublished, the app opens the home screen instead).
     */
    public record Reminder(boolean enabled, String title, String body, String time, List<Integer> days,
                           String babSlug) {

        public Reminder {
            title = clean(title);
            body = clean(body);
            babSlug = clean(babSlug);
            time = time == null || time.isBlank() ? "20:00" : time.strip();
            try {
                time = LocalTime.parse(time).toString();  // "8:00" is refused, "08:00" kept as is
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Reminder time must be HH:mm, got '" + time + "'", e);
            }
            TreeSet<Integer> unique = new TreeSet<>(days == null || days.isEmpty() ? List.of(1, 2, 3, 4, 5, 6, 7) : days);
            if (unique.first() < 1 || unique.last() > 7) {
                throw new IllegalArgumentException("Reminder days must be 1 (Monday) to 7 (Sunday), got " + days);
            }
            days = List.copyOf(unique);
            // Nothing to show: treat as switched off rather than send an empty notification.
            enabled = enabled && title != null && body != null;
        }

        static Reminder off() {
            return new Reminder(false, null, null, null, null, null);
        }

        private static String clean(String s) {
            return s == null || s.isBlank() ? null : s.strip();
        }
    }
}
