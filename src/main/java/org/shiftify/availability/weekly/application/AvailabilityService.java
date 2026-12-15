package org.shiftify.availability.weekly.application;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.domain.AvailabilityChanged;
import org.shiftify.availability.weekly.domain.EmployeeAvailability;
import org.shiftify.availability.weekly.domain.WeeklyAvailability;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
public class AvailabilityService {
    private final AvailabilityStore store;
    private final EventOutbox outbox;
    private final Clock clock;

    AvailabilityService(AvailabilityStore store, EventOutbox outbox, Clock clock) {
        this.store = store;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EmployeeAvailability get(UUID orgId, UUID employeeId) {
        return store.find(orgId, employeeId);
    }

    @Transactional(readOnly = true)
    public List<EmployeeAvailability> getAll(UUID orgId, List<UUID> employeeIds) {
        return store.findAll(orgId, employeeIds);
    }

    /**
     * Replaces the employee's week and queues availability.changed in the same transaction. Saving the same week
     * again changes nothing and emits nothing.
     *
     * @throws StaleVersion when {@code expectedVersion} is given and the stored version differs
     */
    @Transactional
    public EmployeeAvailability replace(UUID orgId, UUID employeeId, WeeklyAvailability weekly,
                                        @Nullable Integer expectedVersion) {
        var current = store.lock(orgId, employeeId);
        if (expectedVersion != null && expectedVersion != current.version()) {
            throw new StaleVersion(current.version());
        }
        if (current.weekly().equals(weekly)) {
            return current;
        }
        var now = clock.instant();
        var changed = new EmployeeAvailability(employeeId, weekly, current.version() + 1, now);
        store.save(orgId, changed);
        outbox.add(new AvailabilityChanged(UUID.randomUUID(), orgId, changed, now));
        return changed;
    }
}
