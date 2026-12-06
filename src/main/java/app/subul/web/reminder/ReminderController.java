package app.subul.web.reminder;

import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.reminder.ReminderSettings;

/** Public: the app reads this on start and (re)schedules its local reminders from it. */
@RestController
@Tag(name = "Reminders")
class ReminderController {

    private final ReminderSettings reminders;

    ReminderController(ReminderSettings reminders) {
        this.reminders = reminders;
    }

    @GetMapping("/api/v1/reminders")
    @Operation(summary = "Wording, days and time of the daily and the suggest reminders")
    ResponseEntity<ReminderSettings> reminders() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1))).body(reminders);
    }
}
