package org.shiftify.availability.weekly.persistence;

import org.shiftify.availability.weekly.application.EventOutbox;
import org.shiftify.availability.weekly.domain.AvailabilityChanged;
import org.shiftify.availability.weekly.domain.TimeOfDay;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/** Writes availability.changed v1 (contracts/events/availability.changed.v1.schema.json) to the outbox. */
@Repository
class OutboxEvents implements EventOutbox {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    OutboxEvents(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void add(AvailabilityChanged event) {
        var availability = event.availability();
        var payload = new LinkedHashMap<String, Object>();
        payload.put("event_id", event.eventId());
        payload.put("org_id", event.orgId());
        payload.put("occurred_at", event.occurredAt().toString());
        payload.put("employee_id", availability.employeeId());
        payload.put("version", availability.version());
        payload.put("slots", availability.weekly().slots().stream()
                .map(slot -> Map.of(
                        "day", slot.day().value(),
                        "start", TimeOfDay.format(slot.start()),
                        "end", TimeOfDay.format(slot.end()),
                        "kind", slot.kind().value()))
                .toList());
        jdbc.sql("""
                        INSERT INTO outbox (id, aggregatetype, aggregateid, type, payload)
                        VALUES (:id, 'availability', :employeeId, 'availability.changed', CAST(:payload AS jsonb))
                        """)
                .param("id", event.eventId())
                .param("employeeId", availability.employeeId().toString())
                .param("payload", json.writeValueAsString(payload))
                .update();
    }
}
