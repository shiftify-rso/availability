package org.shiftify.availability.weekly.persistence;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.application.AvailabilityStore;
import org.shiftify.availability.weekly.domain.AvailabilityKind;
import org.shiftify.availability.weekly.domain.EmployeeAvailability;
import org.shiftify.availability.weekly.domain.Slot;
import org.shiftify.availability.weekly.domain.Weekday;
import org.shiftify.availability.weekly.domain.WeeklyAvailability;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcAvailabilityStore implements AvailabilityStore {
    private final JdbcClient jdbc;
    private final Tenant tenant;

    JdbcAvailabilityStore(JdbcClient jdbc, Tenant tenant) {
        this.jdbc = jdbc;
        this.tenant = tenant;
    }

    @Override
    public EmployeeAvailability find(UUID orgId, UUID employeeId) {
        tenant.use(orgId);
        return read(employeeId, "").orElseGet(() -> EmployeeAvailability.none(employeeId));
    }

    @Override
    public List<EmployeeAvailability> findAll(UUID orgId, List<UUID> employeeIds) {
        tenant.use(orgId);
        var ids = employeeIds.toArray(UUID[]::new);
        var headers = new HashMap<UUID, Header>();
        jdbc.sql("SELECT employee_id, version, updated_at FROM employee_availability WHERE employee_id = ANY(:ids)")
                .param("ids", ids)
                .query((row, number) -> headers.put(row.getObject("employee_id", UUID.class),
                        new Header(row.getInt("version"), row.getTimestamp("updated_at"))))
                .list();
        var slots = new HashMap<UUID, List<Slot>>();
        jdbc.sql("""
                        SELECT employee_id, day_of_week, start_minute, end_minute, kind FROM weekly_slots
                        WHERE employee_id = ANY(:ids) ORDER BY employee_id, day_of_week, start_minute
                        """)
                .param("ids", ids)
                .query((row, number) -> slots.computeIfAbsent(row.getObject("employee_id", UUID.class), id -> new ArrayList<>())
                        .add(new Slot(Weekday.values()[row.getInt("day_of_week") - 1], row.getInt("start_minute"),
                                row.getInt("end_minute"), AvailabilityKind.parse(row.getString("kind")))))
                .list();
        return employeeIds.stream().map(id -> {
            var header = headers.get(id);
            if (header == null) {
                return EmployeeAvailability.none(id);
            }
            var updatedAt = header.updatedAt();
            return new EmployeeAvailability(id, new WeeklyAvailability(slots.getOrDefault(id, List.of())),
                    header.version(), updatedAt == null ? null : updatedAt.toInstant());
        }).toList();
    }

    @Override
    public EmployeeAvailability lock(UUID orgId, UUID employeeId) {
        tenant.use(orgId);
        jdbc.sql("""
                        INSERT INTO employee_availability (org_id, employee_id, version) VALUES (:orgId, :employeeId, 0)
                        ON CONFLICT (org_id, employee_id) DO NOTHING
                        """)
                .param("orgId", orgId)
                .param("employeeId", employeeId)
                .update();
        return read(employeeId, " FOR UPDATE").orElseThrow();
    }

    @Override
    public void save(UUID orgId, EmployeeAvailability availability) {
        tenant.use(orgId);
        var employeeId = availability.employeeId();
        jdbc.sql("UPDATE employee_availability SET version = :version, updated_at = :updatedAt WHERE employee_id = :employeeId")
                .param("version", availability.version())
                .param("updatedAt", availability.updatedAt() == null ? null : Timestamp.from(availability.updatedAt()))
                .param("employeeId", employeeId)
                .update();
        jdbc.sql("DELETE FROM weekly_slots WHERE employee_id = :employeeId").param("employeeId", employeeId).update();
        for (var slot : availability.weekly().slots()) {
            jdbc.sql("""
                            INSERT INTO weekly_slots (org_id, employee_id, day_of_week, start_minute, end_minute, kind)
                            VALUES (:orgId, :employeeId, :day, :start, :end, :kind)
                            """)
                    .param("orgId", orgId)
                    .param("employeeId", employeeId)
                    .param("day", slot.day().ordinal() + 1)
                    .param("start", slot.start())
                    .param("end", slot.end())
                    .param("kind", slot.kind().value())
                    .update();
        }
    }

    private Optional<EmployeeAvailability> read(UUID employeeId, String lock) {
        var header = jdbc.sql("SELECT version, updated_at FROM employee_availability WHERE employee_id = :employeeId" + lock)
                .param("employeeId", employeeId)
                .query((row, number) -> new Header(row.getInt("version"), row.getTimestamp("updated_at")))
                .optional();
        if (header.isEmpty()) {
            return Optional.empty();
        }
        var slots = jdbc.sql("""
                        SELECT day_of_week, start_minute, end_minute, kind FROM weekly_slots
                        WHERE employee_id = :employeeId ORDER BY day_of_week, start_minute
                        """)
                .param("employeeId", employeeId)
                .query((row, number) -> new Slot(Weekday.values()[row.getInt("day_of_week") - 1],
                        row.getInt("start_minute"), row.getInt("end_minute"), AvailabilityKind.parse(row.getString("kind"))))
                .list();
        var updatedAt = header.get().updatedAt();
        return Optional.of(new EmployeeAvailability(employeeId, new WeeklyAvailability(slots), header.get().version(),
                updatedAt == null ? null : updatedAt.toInstant()));
    }

    private record Header(int version, @Nullable Timestamp updatedAt) {
    }
}
