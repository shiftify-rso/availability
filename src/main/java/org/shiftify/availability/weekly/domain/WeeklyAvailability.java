package org.shiftify.availability.weekly.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * An employee's recurring week. Normalized: slots sorted by day and start, and touching slots of the same kind
 * merged, so equal weeks are equal records. Slots of a day never overlap.
 */
public record WeeklyAvailability(List<Slot> slots) {
    private static final Comparator<Slot> ORDER = Comparator.comparing(Slot::day).thenComparingInt(Slot::start);

    public static final int MAX_SLOTS = 7 * 48;
    public static final WeeklyAvailability EMPTY = new WeeklyAvailability(List.of());

    public WeeklyAvailability {
        if (slots.size() > MAX_SLOTS) {
            throw new InvalidAvailability(null, Violation.TOO_MANY_SLOTS);
        }
        var input = List.copyOf(slots);
        var order = IntStream.range(0, input.size()).boxed()
                .sorted(Comparator.comparing(input::get, ORDER))
                .toList();
        var normalized = new ArrayList<Slot>();
        for (int index : order) {
            var slot = input.get(index);
            var previous = normalized.isEmpty() ? null : normalized.getLast();
            if (previous != null && previous.day() == slot.day() && slot.start() < previous.end()) {
                throw new InvalidAvailability(null, Violation.OVERLAPPING_SLOTS).atSlot(index);
            }
            if (previous != null && previous.day() == slot.day() && slot.start() == previous.end()
                    && slot.kind() == previous.kind()) {
                normalized.set(normalized.size() - 1,
                        new Slot(slot.day(), previous.start(), slot.end(), slot.kind()));
            } else {
                normalized.add(slot);
            }
        }
        slots = List.copyOf(normalized);
    }
}
