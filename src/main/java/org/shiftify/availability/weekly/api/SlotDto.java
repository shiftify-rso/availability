package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.domain.AvailabilityKind;
import org.shiftify.availability.weekly.domain.Slot;
import org.shiftify.availability.weekly.domain.SlotField;
import org.shiftify.availability.weekly.domain.TimeOfDay;
import org.shiftify.availability.weekly.domain.Weekday;

record SlotDto(@Nullable String day, @Nullable String start, @Nullable String end, @Nullable String kind) {

    static SlotDto of(Slot slot) {
        return new SlotDto(slot.day().value(), TimeOfDay.format(slot.start()), TimeOfDay.format(slot.end()),
                slot.kind().value());
    }

    Slot toSlot() {
        return new Slot(Weekday.parse(day), TimeOfDay.parse(start, SlotField.START), TimeOfDay.parse(end, SlotField.END),
                AvailabilityKind.parse(kind));
    }
}
