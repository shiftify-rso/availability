package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** An error the API layer itself detects, answered as problem+json with a code. */
class ApiProblem extends RuntimeException {
    private final ProblemDetail problem;

    ApiProblem(HttpStatus status, @Nullable String field, String code, String detail) {
        super(detail);
        problem = ApiErrors.problem(status, field, code, detail);
    }

    static ApiProblem badRequest(@Nullable String field, String code, String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, field, code, detail);
    }

    ProblemDetail problem() {
        return problem;
    }
}
