package org.shiftify.availability.weekly.api;

import org.jspecify.annotations.Nullable;
import org.shiftify.availability.weekly.application.StaleVersion;
import org.shiftify.availability.weekly.domain.InvalidAvailability;
import org.shiftify.availability.weekly.domain.WeeklyAvailability;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Locale;

/** Maps errors to problem+json; {@code field} uses the API's own names, e.g. {@code slots[2].end}. */
@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    static ProblemDetail problem(HttpStatus status, @Nullable String field, @Nullable String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        if (field != null) {
            problem.setProperty("field", field);
        }
        if (code != null) {
            problem.setProperty("code", code);
        }
        return problem;
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> apiProblem(ApiProblem error) {
        return ResponseEntity.of(error.problem()).build();
    }

    @ExceptionHandler
    ProblemDetail invalidAvailability(InvalidAvailability error) {
        var detail = switch (error.violation()) {
            case INVALID_DAY -> "day must be monday, tuesday, wednesday, thursday, friday, saturday or sunday.";
            case INVALID_TIME -> "Times must be HH:MM between 00:00 and 24:00.";
            case EMPTY_RANGE -> "end must be after start.";
            case INVALID_KIND -> "kind must be unavailable, prefer_not or prefer.";
            case OVERLAPPING_SLOTS -> "This slot overlaps another slot on the same day.";
            case TOO_MANY_SLOTS -> "At most " + WeeklyAvailability.MAX_SLOTS + " slots are allowed.";
        };
        return problem(HttpStatus.BAD_REQUEST, field(error), error.violation().name(), detail);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> staleVersion(StaleVersion error) {
        var problem = problem(HttpStatus.PRECONDITION_FAILED, null, "STALE_VERSION", error.getMessage());
        problem.setProperty("current_version", error.currentVersion());
        return ResponseEntity.of(problem).eTag("\"" + error.currentVersion() + "\"").build();
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail storageUnavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, null, null, "Availability storage is unavailable. Try again shortly.");
    }

    @ExceptionHandler
    ProblemDetail storageFailed(DataAccessException error) {
        logger.error("Availability storage failed", error);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, null, null, "The availability storage failed.");
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException error, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var problem = problem(HttpStatus.BAD_REQUEST, null, "MALFORMED_REQUEST",
                "The request body is not a valid JSON availability.");
        return handleExceptionInternal(error, problem, headers, status, request);
    }

    private static @Nullable String field(InvalidAvailability error) {
        if (error.slot() == null) {
            return "slots";
        }
        var slot = "slots[" + error.slot() + "]";
        return error.field() == null ? slot : slot + "." + error.field().name().toLowerCase(Locale.ROOT);
    }
}
