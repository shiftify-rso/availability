package org.shiftify.availability.weekly.domain;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Locale;

/** {@code unavailable} is a hard constraint for scheduling; the preferences are soft (general SPEC §5). */
public enum AvailabilityKind {
    UNAVAILABLE, PREFER_NOT, PREFER;

    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static AvailabilityKind parse(@Nullable String value) {
        return Arrays.stream(values())
                .filter(kind -> kind.value().equals(value))
                .findFirst()
                .orElseThrow(() -> new InvalidAvailability(SlotField.KIND, Violation.INVALID_KIND));
    }
}
