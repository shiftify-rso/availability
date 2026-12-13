package org.shiftify.availability.weekly.domain;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Locale;

public enum Weekday {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Weekday parse(@Nullable String value) {
        return Arrays.stream(values())
                .filter(day -> day.value().equals(value))
                .findFirst()
                .orElseThrow(() -> new InvalidAvailability(SlotField.DAY, Violation.INVALID_DAY));
    }
}
