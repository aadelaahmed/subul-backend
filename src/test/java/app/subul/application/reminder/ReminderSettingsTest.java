package app.subul.application.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.subul.application.reminder.ReminderSettings.DailyLengths;
import app.subul.application.reminder.ReminderSettings.Reminder;

class ReminderSettingsTest {

    @Test
    void daysAreSortedAndDeduplicatedAndDefaultToEveryDay() {
        assertThat(new Reminder(true, "t", "b", "21:00", List.of(5, 2, 5), null).days()).containsExactly(2, 5);
        assertThat(new Reminder(true, "t", "b", "21:00", null, null).days()).containsExactly(1, 2, 3, 4, 5, 6, 7);
        assertThat(new Reminder(true, "t", "b", "21:00", List.of(), null).days()).hasSize(7);
    }

    @Test
    void timeIsHoursAndMinutesWithA2000Default() {
        assertThat(new Reminder(true, "t", "b", " 07:30 ", null, null).time()).isEqualTo("07:30");
        assertThat(new Reminder(true, "t", "b", null, null, null).time()).isEqualTo("20:00");
        assertThatThrownBy(() -> new Reminder(true, "t", "b", "25:00", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Reminder(true, "t", "b", "8pm", null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dayNumbersOutsideMondayToSundayAreRefused() {
        assertThatThrownBy(() -> new Reminder(true, "t", "b", "20:00", List.of(0, 3), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Reminder(true, "t", "b", "20:00", List.of(8), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aReminderWithNothingToSayIsSwitchedOff() {
        assertThat(new Reminder(true, " ", "b", "20:00", null, null).enabled()).isFalse();
        assertThat(new Reminder(true, "t", null, "20:00", null, null).enabled()).isFalse();
        assertThat(new Reminder(false, "t", "b", "20:00", null, null).enabled()).isFalse();
        assertThat(new Reminder(true, " t ", " b ", "20:00", null, " tazkiya ").babSlug()).isEqualTo("tazkiya");
    }

    @Test
    void missingSectionsAreOff() {
        ReminderSettings none = new ReminderSettings(null, null, null);
        assertThat(none.daily().enabled()).isFalse();
        assertThat(none.suggest().enabled()).isFalse();
        assertThat(none.dailyLengths().enabled()).isFalse();
        assertThat(none.dailyLengths().mediumDays()).isEmpty();
    }

    @Test
    void dailyLengthDaysAreSortedChecked_andCannotOverlap() {
        DailyLengths week = new DailyLengths(true, List.of(2, 2), List.of(5), " s ", "", null);
        assertThat(week.mediumDays()).containsExactly(2);
        assertThat(week.longDays()).containsExactly(5);
        assertThat(week.shortBody()).isEqualTo("s");
        assertThat(week.mediumBody()).isNull(); // empty text: the app uses the daily body
        assertThat(new DailyLengths(true, null, List.of(), null, null, null).mediumDays()).isEmpty();
        assertThatThrownBy(() -> new DailyLengths(true, List.of(5), List.of(5), null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("both");
        assertThatThrownBy(() -> new DailyLengths(true, List.of(0), null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("medium days");
        assertThatThrownBy(() -> new DailyLengths(true, null, List.of(8), null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("long days");
    }
}
