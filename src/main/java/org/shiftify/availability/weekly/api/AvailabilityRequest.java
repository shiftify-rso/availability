package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.domain.InvalidAvailability;
import org.shiftify.availability.weekly.domain.Slot;
import org.shiftify.availability.weekly.domain.WeeklyAvailability;

import java.util.ArrayList;
import java.util.List;

record AvailabilityRequest(@Nullable List<SlotDto> slots) {

    WeeklyAvailability toWeekly() {
        var input = slots == null ? List.<SlotDto>of() : slots;
        var parsed = new ArrayList<Slot>(input.size());
        for (int index = 0; index < input.size(); index++) {
            try {
                parsed.add(input.get(index).toSlot());
            } catch (InvalidAvailability invalid) {
                throw invalid.atSlot(index);
            }
        }
        return new WeeklyAvailability(parsed);
    }
}
