package org.shiftify.availability.weekly.domain;

import java.time.Instant;
import java.util.UUID;

public record AvailabilityChanged(UUID eventId, UUID orgId, EmployeeAvailability availability, Instant occurredAt) {
}
