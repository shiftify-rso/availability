package org.shiftify.availability.weekly.api;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EmployeesBatchTest extends AvailabilityApiTest {

    @Test
    void returnsEveryRequestedEmployeeInOrder() throws Exception {
        assertThat(put(employeeToken(), List.of(slot("monday", "08:00", "12:00", "unavailable")), null).statusCode())
                .isEqualTo(200);
        var without = UUID.randomUUID();

        var response = get(token("manager", org, UUID.randomUUID()),
                "/v1/availability/employees?ids=" + without + "," + employee + "," + without);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var employees = body(response).path("employees");
        assertThat(employees.size()).isEqualTo(2);
        assertThat(employees.get(0).path("employee_id").asString()).isEqualTo(without.toString());
        assertThat(employees.get(0).path("version").asInt()).isZero();
        assertThat(employees.get(0).path("slots").isEmpty()).isTrue();
        assertThat(employees.get(1).path("employee_id").asString()).isEqualTo(employee.toString());
        assertThat(employees.get(1).path("version").asInt()).isEqualTo(1);
        assertThat(employees.get(1).path("slots").get(0).path("kind").asString()).isEqualTo("unavailable");
    }

    @Test
    void otherOrganizationsSeeEmptyWeeks() throws Exception {
        assertThat(put(employeeToken(), List.of(slot("monday", "08:00", "12:00", "prefer")), null).statusCode())
                .isEqualTo(200);

        var response = get(token("admin", UUID.randomUUID(), UUID.randomUUID()), "/v1/availability/employees?ids=" + employee);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(body(response).path("employees").get(0).path("slots").isEmpty()).isTrue();
    }

    @Test
    void onlyAdminsAndManagersWithValidIds() throws Exception {
        var path = "/v1/availability/employees?ids=" + employee;
        assertThat(get(employeeToken(), path).statusCode()).isEqualTo(403);

        var admin = token("admin", org, UUID.randomUUID());
        var invalid = get(admin, "/v1/availability/employees?ids=not-a-uuid");
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(body(invalid).path("code").asString()).isEqualTo("INVALID_EMPLOYEE_IDS");
        assertThat(get(admin, "/v1/availability/employees?ids=").statusCode()).isEqualTo(400);
        var tooMany = String.join(",", java.util.stream.Stream.generate(() -> UUID.randomUUID().toString())
                .limit(AvailabilityController.MAX_BATCH + 1).toList());
        assertThat(get(admin, "/v1/availability/employees?ids=" + tooMany).statusCode()).isEqualTo(400);
    }
}
