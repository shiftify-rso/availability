package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.domain.EmployeeAvailability;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record AvailabilityResponse(UUID employeeId, int version, @Nullable Instant updatedAt, List<SlotDto> slots) {

    static AvailabilityResponse of(EmployeeAvailability availability) {
        return new AvailabilityResponse(availability.employeeId(), availability.version(), availability.updatedAt(),
                availability.weekly().slots().stream().map(SlotDto::of).toList());
    }
}
