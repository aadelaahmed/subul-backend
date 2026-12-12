package app.subul.application.reminder;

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
 * same numbers). The app shows the week from Saturday to Friday; only the numbering is ISO.
 * {@code time} is "HH:mm" in the phone's own time zone.
 */
@ConfigurationProperties("app.reminders")
public record ReminderSettings(Reminder daily, Reminder suggest, DailyLengths dailyLengths) {

    public ReminderSettings {
        daily = daily == null ? Reminder.off() : daily;
        suggest = suggest == null ? Reminder.off() : suggest;
        dailyLengths = dailyLengths == null ? DailyLengths.off() : dailyLengths;
    }

    /**
     * Which length of clip the daily reminder opens on each day: a medium clip on {@code mediumDays}, a
     * long one on {@code longDays}, a short one on every other day. Off: any clip of the bab, as before.
     * Each kind may have its own notification text; a missing one uses the daily reminder's body.
     * A separate block (not inside {@code daily}) so app versions that predate it read the same JSON.
     */
    public record DailyLengths(boolean enabled, List<Integer> mediumDays, List<Integer> longDays,
                               String shortBody, String mediumBody, String longBody) {

        public DailyLengths {
            mediumDays = days(mediumDays, "medium");
            longDays = days(longDays, "long");
            for (Integer d : mediumDays) {
                if (longDays.contains(d)) {
                    throw new IllegalArgumentException("Day " + d + " is both a medium and a long reminder day");
                }
            }
            shortBody = Reminder.clean(shortBody);
            mediumBody = Reminder.clean(mediumBody);
            longBody = Reminder.clean(longBody);
        }

        static DailyLengths off() {
            return new DailyLengths(false, null, null, null, null, null);
        }

        private static List<Integer> days(List<Integer> days, String kind) {
            TreeSet<Integer> unique = new TreeSet<>(days == null ? List.of() : days);
            if (!unique.isEmpty() && (unique.first() < 1 || unique.last() > 7)) {
                throw new IllegalArgumentException(
                        "Reminder " + kind + " days must be 1 (Monday) to 7 (Sunday), got " + days);
            }
            return List.copyOf(unique);
        }
    }

    /**
     * One reminder. {@code babSlug} is only used by the daily one: tapping it opens the next clip of that
     * bab (if the bab is missing or unpublished, the app opens the home screen instead). Null (the default):
     * the app picks a different bab every day and puts its name where the texts say {@code {bab}} (N21).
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

        static String clean(String s) {
            return s == null || s.isBlank() ? null : s.strip();
        }
    }
}
