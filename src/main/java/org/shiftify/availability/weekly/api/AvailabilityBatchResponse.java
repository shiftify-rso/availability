package org.shiftify.availability.weekly.api;

import org.shiftify.availability.weekly.domain.EmployeeAvailability;

import java.util.List;

record AvailabilityBatchResponse(List<AvailabilityResponse> employees) {

    static AvailabilityBatchResponse of(List<EmployeeAvailability> availabilities) {
        return new AvailabilityBatchResponse(availabilities.stream().map(AvailabilityResponse::of).toList());
    }
}
