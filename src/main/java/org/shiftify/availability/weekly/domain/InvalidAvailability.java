package org.shiftify.availability.weekly.domain;

import org.jspecify.annotations.Nullable;

/** A rejected slot list. {@code slot} is the slot's position in the input, when one slot is at fault. */
public class InvalidAvailability extends RuntimeException {
    private final @Nullable Integer slot;
    private final @Nullable SlotField field;
    private final Violation violation;

    public InvalidAvailability(@Nullable SlotField field, Violation violation) {
        this(null, field, violation);
    }

    private InvalidAvailability(@Nullable Integer slot, @Nullable SlotField field, Violation violation) {
        super(violation + (slot == null ? "" : " in slot " + slot) + (field == null ? "" : " on " + field));
        this.slot = slot;
        this.field = field;
        this.violation = violation;
    }

    public InvalidAvailability atSlot(int index) {
        return new InvalidAvailability(index, field, violation);
    }

    public @Nullable Integer slot() {
        return slot;
    }

    public @Nullable SlotField field() {
        return field;
    }

    public Violation violation() {
        return violation;
    }
}
