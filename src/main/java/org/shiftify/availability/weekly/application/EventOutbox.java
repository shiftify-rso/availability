package org.shiftify.availability.weekly.application;

import org.shiftify.availability.weekly.domain.AvailabilityChanged;

/** Writes events in the caller's transaction; Debezium publishes them after the commit. */
public interface EventOutbox {
    void add(AvailabilityChanged event);
}
