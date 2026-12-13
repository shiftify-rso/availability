package org.shiftify.availability.weekly.domain;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/** {@code version} counts the saved changes; 0 and no {@code updatedAt} mean the employee never set any. */
public record EmployeeAvailability(UUID employeeId, WeeklyAvailability weekly, int version, @Nullable Instant updatedAt) {

    public static EmployeeAvailability none(UUID employeeId) {
        return new EmployeeAvailability(employeeId, WeeklyAvailability.EMPTY, 0, null);
    }
}
