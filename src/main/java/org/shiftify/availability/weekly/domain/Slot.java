package org.shiftify.availability.weekly.domain;

/** One weekly time range, in minutes after midnight: {@code start} inclusive, {@code end} exclusive. */
public record Slot(Weekday day, int start, int end, AvailabilityKind kind) {

    public Slot {
        if (start < 0 || end > TimeOfDay.END_OF_DAY) {
            throw new InvalidAvailability(SlotField.END, Violation.INVALID_TIME);
        }
        if (end <= start) {
            throw new InvalidAvailability(SlotField.END, Violation.EMPTY_RANGE);
        }
    }
}
