package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.application.AvailabilityService;
import org.shiftify.availability.weekly.domain.EmployeeAvailability;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** The version is the ETag; If-Match on PUT makes a save fail instead of overwriting a newer week. */
@RestController
@RequestMapping("/v1/availability")
class AvailabilityController {
    static final int MAX_BATCH = 100;
    private static final Pattern VERSION_TAG = Pattern.compile("(?:W/)?\"?([0-9]{1,9})\"?");

    private final AvailabilityService availability;

    AvailabilityController(AvailabilityService availability) {
        this.availability = availability;
    }

    @GetMapping("/me")
    ResponseEntity<AvailabilityResponse> mine(@AuthenticationPrincipal Jwt token) {
        return respond(availability.get(Organization.of(token), Caller.employeeId(token)));
    }

    @PutMapping("/me")
    ResponseEntity<AvailabilityResponse> replaceMine(@AuthenticationPrincipal Jwt token,
                                                     @RequestHeader(name = "If-Match", required = false) @Nullable String ifMatch,
                                                     @RequestBody AvailabilityRequest request) {
        var orgId = Organization.of(token);
        var employeeId = Caller.employeeId(token);
        return respond(availability.replace(orgId, employeeId, request.toWeekly(), expectedVersion(ifMatch)));
    }

    @GetMapping("/employees/{employeeId}")
    ResponseEntity<AvailabilityResponse> ofEmployee(@AuthenticationPrincipal Jwt token, @PathVariable String employeeId) {
        var orgId = Organization.of(token);
        return respond(availability.get(orgId, parseEmployeeId(employeeId)));
    }

    /** Several employees in one call, e.g. for rules validating a schedule. Order follows {@code ids}, duplicates dropped. */
    @GetMapping("/employees")
    AvailabilityBatchResponse ofEmployees(@AuthenticationPrincipal Jwt token, @RequestParam("ids") String ids) {
        var orgId = Organization.of(token);
        return AvailabilityBatchResponse.of(availability.getAll(orgId, parseEmployeeIds(ids)));
    }

    private static ResponseEntity<AvailabilityResponse> respond(EmployeeAvailability current) {
        return ResponseEntity.ok().eTag("\"" + current.version() + "\"").body(AvailabilityResponse.of(current));
    }

    private static @Nullable Integer expectedVersion(@Nullable String ifMatch) {
        if (ifMatch == null) {
            return null;
        }
        var match = VERSION_TAG.matcher(ifMatch.strip());
        if (!match.matches()) {
            throw ApiProblem.badRequest(null, "INVALID_IF_MATCH", "If-Match must be a version this API returned as ETag.");
        }
        return Integer.parseInt(match.group(1));
    }

    private static List<UUID> parseEmployeeIds(String ids) {
        List<UUID> parsed;
        try {
            parsed = Arrays.stream(ids.split(",")).map(String::strip).filter(id -> !id.isEmpty())
                    .map(UUID::fromString).distinct().toList();
        } catch (IllegalArgumentException notAUuid) {
            throw ApiProblem.badRequest("ids", "INVALID_EMPLOYEE_IDS", "ids must be comma-separated uuids.");
        }
        if (parsed.isEmpty() || parsed.size() > MAX_BATCH) {
            throw ApiProblem.badRequest("ids", "INVALID_EMPLOYEE_IDS", "ids must hold 1 to " + MAX_BATCH + " uuids.");
        }
        return parsed;
    }

    private static UUID parseEmployeeId(String employeeId) {
        try {
            return UUID.fromString(employeeId);
        } catch (IllegalArgumentException notAUuid) {
            throw new ApiProblem(HttpStatus.NOT_FOUND, null, "EMPLOYEE_NOT_FOUND", "The employee id is not a uuid.");
        }
    }
}
