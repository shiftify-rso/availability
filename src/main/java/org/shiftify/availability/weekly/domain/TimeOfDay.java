package org.shiftify.availability.weekly.domain;

import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

/** Wall-clock time as minutes after midnight, written "HH:MM"; "24:00" is the end of the day. */
public final class TimeOfDay {
    public static final int END_OF_DAY = 24 * 60;
    private static final Pattern TEXT = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]|24:00");

    private TimeOfDay() {
    }

    public static int parse(@Nullable String text, SlotField field) {
        if (text == null || !TEXT.matcher(text).matches()) {
            throw new InvalidAvailability(field, Violation.INVALID_TIME);
        }
        return Integer.parseInt(text.substring(0, 2)) * 60 + Integer.parseInt(text.substring(3));
    }

    public static String format(int minutes) {
        return "%02d:%02d".formatted(minutes / 60, minutes % 60);
    }
}
