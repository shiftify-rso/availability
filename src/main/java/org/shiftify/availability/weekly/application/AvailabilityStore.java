package org.shiftify.availability.weekly.application;

import org.shiftify.availability.weekly.domain.EmployeeAvailability;

import java.util.UUID;

public interface AvailabilityStore {
    EmployeeAvailability find(UUID orgId, UUID employeeId);

    /** Locks the employee's availability until the transaction ends, so concurrent saves take turns. */
    EmployeeAvailability lock(UUID orgId, UUID employeeId);

    void save(UUID orgId, EmployeeAvailability availability);
}
