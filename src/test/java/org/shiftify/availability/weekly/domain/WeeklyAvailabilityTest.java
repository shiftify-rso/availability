package org.shiftify.availability.weekly.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.shiftify.availability.weekly.domain.AvailabilityKind.PREFER;
import static org.shiftify.availability.weekly.domain.AvailabilityKind.UNAVAILABLE;
import static org.shiftify.availability.weekly.domain.Weekday.MONDAY;
import static org.shiftify.availability.weekly.domain.Weekday.SUNDAY;

class WeeklyAvailabilityTest {

    @Test
    void sortsAndMergesTouchingSlotsOfTheSameKind() {
        var week = new WeeklyAvailability(List.of(
                new Slot(SUNDAY, 0, 60, UNAVAILABLE),
                new Slot(MONDAY, 600, 720, PREFER),
                new Slot(MONDAY, 480, 600, PREFER),
                new Slot(MONDAY, 720, 780, UNAVAILABLE)));

        assertThat(week.slots()).containsExactly(
                new Slot(MONDAY, 480, 720, PREFER),
                new Slot(MONDAY, 720, 780, UNAVAILABLE),
                new Slot(SUNDAY, 0, 60, UNAVAILABLE));
        assertThat(week).isEqualTo(new WeeklyAvailability(week.slots()));
    }

    @Test
    void rejectsOverlapsWithTheIndexOfTheLaterSlot() {
        assertThatThrownBy(() -> new WeeklyAvailability(List.of(
                new Slot(MONDAY, 600, 700, PREFER), new Slot(MONDAY, 480, 601, UNAVAILABLE))))
                .isInstanceOfSatisfying(InvalidAvailability.class, error -> {
                    assertThat(error.violation()).isEqualTo(Violation.OVERLAPPING_SLOTS);
                    assertThat(error.slot()).isZero();
                });
    }

    @Test
    void readsAndWritesTimesUpToTheEndOfTheDay() {
        assertThat(TimeOfDay.parse("00:00", SlotField.START)).isZero();
        assertThat(TimeOfDay.parse("24:00", SlotField.END)).isEqualTo(TimeOfDay.END_OF_DAY);
        assertThat(TimeOfDay.format(TimeOfDay.END_OF_DAY)).isEqualTo("24:00");
        assertThat(TimeOfDay.format(510)).isEqualTo("08:30");
        assertThatThrownBy(() -> TimeOfDay.parse("24:30", SlotField.END)).isInstanceOf(InvalidAvailability.class);
        assertThatThrownBy(() -> TimeOfDay.parse("8:00", SlotField.START)).isInstanceOf(InvalidAvailability.class);
        assertThatThrownBy(() -> new Slot(MONDAY, 600, 600, PREFER)).isInstanceOf(InvalidAvailability.class);
    }
}
