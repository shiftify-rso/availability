package org.shiftify.availability.weekly.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;
import java.util.regex.Pattern;

/** The caller's organization: the access token's org_id claim (general SPEC §1). */
final class Organization {
    private static final Pattern UUID_TEXT =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private Organization() {
    }

    static UUID of(Jwt token) {
        if (token.getClaims().get("org_id") instanceof String orgId && UUID_TEXT.matcher(orgId).matches()) {
            return UUID.fromString(orgId);
        }
        throw new ApiProblem(HttpStatus.FORBIDDEN, null, "ORGANIZATION_REQUIRED",
                "The access token must carry the caller's organization as a uuid in org_id.");
    }
}
