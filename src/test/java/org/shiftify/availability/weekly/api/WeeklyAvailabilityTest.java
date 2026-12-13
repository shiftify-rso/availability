package org.shiftify.availability.weekly.api;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class WeeklyAvailabilityTest extends AvailabilityApiTest {

    @Test
    void anEmployeeWithoutAvailabilityHasAnEmptyWeekAtVersionZero() throws Exception {
        var response = get(employeeToken(), "/v1/availability/me");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("ETag")).hasValue("\"0\"");
        var week = body(response);
        assertThat(week.path("employee_id").asString()).isEqualTo(employee.toString());
        assertThat(week.path("version").asInt()).isZero();
        assertThat(week.path("slots").isEmpty()).isTrue();
    }

    @Test
    void savesANormalizedWeekAndItsEventInOneTransaction() throws Exception {
        var response = put(employeeToken(), List.of(
                slot("tuesday", "12:00", "24:00", "unavailable"),
                slot("monday", "12:00", "16:00", "prefer"),
                slot("monday", "08:00", "12:00", "prefer"),
                slot("monday", "16:00", "18:00", "prefer_not")), null);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("ETag")).hasValue("\"1\"");
        assertThat(slots(body(response))).containsExactly(
                "monday 08:00-16:00 prefer", "monday 16:00-18:00 prefer_not", "tuesday 12:00-24:00 unavailable");
        assertThat(slots(body(get(employeeToken(), "/v1/availability/me")))).containsExactly(
                "monday 08:00-16:00 prefer", "monday 16:00-18:00 prefer_not", "tuesday 12:00-24:00 unavailable");

        var events = events();
        assertThat(events).hasSize(1);
        var event = events.getFirst();
        assertThat(event.path("employee_id").asString()).isEqualTo(employee.toString());
        assertThat(event.path("org_id").asString()).isEqualTo(org.toString());
        assertThat(event.path("version").asInt()).isEqualTo(1);
        assertThat(event.path("occurred_at").asString()).isNotBlank();
        assertThat(slots(event)).containsExactly(
                "monday 08:00-16:00 prefer", "monday 16:00-18:00 prefer_not", "tuesday 12:00-24:00 unavailable");
    }

    @Test
    void savingTheSameWeekAgainChangesNothing() throws Exception {
        var week = List.of(slot("friday", "09:00", "17:00", "prefer"));
        assertThat(put(employeeToken(), week, null).statusCode()).isEqualTo(200);

        var again = put(employeeToken(), week, "\"1\"");

        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(body(again).path("version").asInt()).isEqualTo(1);
        assertThat(events()).hasSize(1);
    }

    @Test
    void ifMatchRejectsASaveBasedOnAnOldVersion() throws Exception {
        assertThat(put(employeeToken(), List.of(slot("monday", "08:00", "12:00", "prefer")), "\"0\"").statusCode())
                .isEqualTo(200);

        var stale = put(employeeToken(), List.of(slot("monday", "08:00", "10:00", "prefer")), "\"0\"");

        assertThat(stale.statusCode()).isEqualTo(412);
        assertThat(body(stale).path("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(body(stale).path("current_version").asInt()).isEqualTo(1);
        assertThat(put(employeeToken(), List.of(), "W/\"1\"").statusCode()).isEqualTo(200);
        assertThat(body(get(employeeToken(), "/v1/availability/me")).path("version").asInt()).isEqualTo(2);
    }

    @Test
    void concurrentSavesTakeTurns() throws Exception {
        var first = CompletableFuture.supplyAsync(() -> send(List.of(slot("monday", "08:00", "12:00", "prefer"))));
        var second = CompletableFuture.supplyAsync(() -> send(List.of(slot("sunday", "08:00", "12:00", "unavailable"))));

        assertThat(first.get().statusCode()).isEqualTo(200);
        assertThat(second.get().statusCode()).isEqualTo(200);
        assertThat(List.of(body(first.get()).path("version").asInt(), body(second.get()).path("version").asInt()))
                .containsExactlyInAnyOrder(1, 2);
        assertThat(events()).hasSize(2);
    }

    @Test
    void validationErrorsNameTheSlotAndField() throws Exception {
        assertError(List.of(slot("someday", "08:00", "12:00", "prefer")), "slots[0].day", "INVALID_DAY");
        assertError(List.of(slot("monday", "08:00", "12:00", "prefer"), slot("monday", "25:00", "26:00", "prefer")),
                "slots[1].start", "INVALID_TIME");
        assertError(List.of(slot("monday", "12:00", "08:00", "prefer")), "slots[0].end", "EMPTY_RANGE");
        assertError(List.of(slot("monday", "08:00", "12:00", "maybe")), "slots[0].kind", "INVALID_KIND");
        assertError(List.of(slot("monday", "08:00", "12:00", "prefer"), slot("monday", "11:00", "13:00", "unavailable")),
                "slots[1]", "OVERLAPPING_SLOTS");
        assertThat(events()).isEmpty();
    }

    @Test
    void managersSeeEmployeesOfTheirOrganizationOnly() throws Exception {
        assertThat(put(employeeToken(), List.of(slot("monday", "08:00", "12:00", "prefer")), null).statusCode())
                .isEqualTo(200);
        var path = "/v1/availability/employees/" + employee;

        var manager = get(token("manager", org, UUID.randomUUID()), path);
        assertThat(manager.statusCode()).isEqualTo(200);
        assertThat(slots(body(manager))).containsExactly("monday 08:00-12:00 prefer");

        var otherOrg = get(token("admin", UUID.randomUUID(), UUID.randomUUID()), path);
        assertThat(otherOrg.statusCode()).isEqualTo(200);
        assertThat(body(otherOrg).path("slots").isEmpty()).isTrue();

        assertThat(get(employeeToken(), path).statusCode()).isEqualTo(403);
        assertThat(get(token("admin", org, employee), "/v1/availability/employees/not-a-uuid").statusCode())
                .isEqualTo(404);
    }

    @Test
    void rejectsCallersWithoutEmployeeOrOrganization() throws Exception {
        assertThat(get(null, "/v1/availability/me").statusCode()).isEqualTo(401);

        var noEmployee = get("admin." + org + ".", "/v1/availability/me");
        assertThat(noEmployee.statusCode()).isEqualTo(403);
        assertThat(body(noEmployee).path("code").asString()).isEqualTo("EMPLOYEE_REQUIRED");

        var noOrg = get("employee.." + employee, "/v1/availability/me");
        assertThat(noOrg.statusCode()).isEqualTo(403);
        assertThat(body(noOrg).path("code").asString()).isEqualTo("ORGANIZATION_REQUIRED");

        assertThat(get("guest." + org + "." + employee, "/v1/availability/me").statusCode()).isEqualTo(403);
    }

    @Test
    void databaseFollowsTheServiceDatabaseRules() throws Exception {
        try (var db = superuser(); var sql = db.createStatement()) {
            var rls = sql.executeQuery("""
                    SELECT relname, relrowsecurity, relforcerowsecurity FROM pg_class
                    WHERE relname IN ('employee_availability', 'weekly_slots', 'outbox') ORDER BY relname""");
            var tables = new ArrayList<String>();
            while (rls.next()) {
                tables.add(rls.getString(1) + ":" + rls.getBoolean(2) + ":" + rls.getBoolean(3));
            }
            assertThat(tables).containsExactly(
                    "employee_availability:true:true", "outbox:false:false", "weekly_slots:true:true");

            var grants = sql.executeQuery("""
                    SELECT has_table_privilege('availability_debezium', 'outbox', 'SELECT'),
                           has_table_privilege('availability_debezium', 'weekly_slots', 'SELECT'),
                           has_database_privilege('public', 'availability', 'CONNECT')""");
            grants.next();
            assertThat(List.of(grants.getBoolean(1), grants.getBoolean(2), grants.getBoolean(3)))
                    .containsExactly(true, false, false);
        }
    }

    private void assertError(List<Map<String, String>> slots, String field, String code) throws Exception {
        var response = put(employeeToken(), slots, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(body(response).path("field").asString()).isEqualTo(field);
        assertThat(body(response).path("code").asString()).isEqualTo(code);
    }

    private HttpResponse<String> send(List<Map<String, String>> slots) {
        try {
            return put(employeeToken(), slots, null);
        } catch (Exception failed) {
            throw new IllegalStateException(failed);
        }
    }

    private static List<String> slots(JsonNode week) {
        var slots = new ArrayList<String>();
        week.path("slots").forEach(slot -> slots.add(slot.path("day").asString() + " " + slot.path("start").asString()
                + "-" + slot.path("end").asString() + " " + slot.path("kind").asString()));
        return slots;
    }

    private List<JsonNode> events() throws SQLException {
        try (var db = superuser(); var query = db.prepareStatement("""
                SELECT payload::text FROM outbox
                WHERE type = 'availability.changed' AND payload ->> 'employee_id' = ? ORDER BY created_at""")) {
            query.setString(1, employee.toString());
            var rows = query.executeQuery();
            var events = new ArrayList<JsonNode>();
            while (rows.next()) {
                events.add(json.readTree(rows.getString(1)));
            }
            return events;
        }
    }
}
