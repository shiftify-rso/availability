package org.shiftify.availability.weekly.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;
import java.util.regex.Pattern;

/** The calling employee: the access token's employee_id claim, set by auth for every employee (general SPEC §10). */
final class Caller {
    private static final Pattern UUID_TEXT =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private Caller() {
    }

    static UUID employeeId(Jwt token) {
        if (token.getClaims().get("employee_id") instanceof String employeeId && UUID_TEXT.matcher(employeeId).matches()) {
            return UUID.fromString(employeeId);
        }
        throw new ApiProblem(HttpStatus.FORBIDDEN, null, "EMPLOYEE_REQUIRED",
                "Only employees have availability; the access token carries no employee_id.");
    }
}
