package com.propzen.admin.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.admin.internal.domain.AdminAuthException;
import com.propzen.identity.DealerReviewException;
import com.propzen.listings.ListingReviewException;
import com.propzen.shared.web.ApiExceptionHandler;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Admin errors as problem details, with the same codes as the user side where the meaning is the same.
 */
@RestControllerAdvice(assignableTypes = {AdminAuthController.class, AdminDealerController.class, AdminCustomerController.class,
        AdminListingController.class})
class AdminExceptionHandler {

    @ExceptionHandler(AdminAuthException.class)
    ResponseEntity<ProblemDetail> authFailed(AdminAuthException e) {
        return switch (e) {
            case AdminAuthException.InvalidCredentials invalid -> respond(HttpStatus.UNAUTHORIZED, "invalid_credentials", e);
            case AdminAuthException.TooManyAttempts tooMany -> withRetryAfter("too_many_attempts", e, tooMany.retryAfter());
            case AdminAuthException.Suspended suspended -> respond(HttpStatus.FORBIDDEN, "account_suspended", e);
            case AdminAuthException.SessionExpired expired -> respond(HttpStatus.UNAUTHORIZED, "session_expired", e);
            case AdminAuthException.TooManyRequests tooMany -> withRetryAfter("too_many_requests", e, tooMany.retryAfter());
            case AdminAuthException.WrongCode wrong -> {
                ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "wrong_code", e.getMessage());
                body.setProperty("attemptsLeft", wrong.attemptsLeft());
                yield ResponseEntity.badRequest().body(body);
            }
            case AdminAuthException.TooManyCodeAttempts tooMany -> respond(HttpStatus.GONE, "too_many_attempts", e);
            case AdminAuthException.CodeExpired expired -> respond(HttpStatus.GONE, "code_expired", e);
            default -> throw e;
        };
    }

    @ExceptionHandler(DealerReviewException.class)
    ResponseEntity<ProblemDetail> reviewFailed(DealerReviewException e) {
        return switch (e) {
            case DealerReviewException.NotFound notFound -> respond(HttpStatus.NOT_FOUND, "dealer_not_found", e);
            case DealerReviewException.NotPending notPending -> respond(HttpStatus.CONFLICT, "dealer_not_pending", e);
            default -> throw e;
        };
    }

    @ExceptionHandler(ListingReviewException.class)
    ResponseEntity<ProblemDetail> listingReviewFailed(ListingReviewException e) {
        return switch (e) {
            case ListingReviewException.NotFound notFound -> respond(HttpStatus.NOT_FOUND, "listing_not_found", e);
            case ListingReviewException.AlreadyReviewed already -> {
                ProblemDetail body = problem(HttpStatus.CONFLICT, "listing_already_reviewed", e.getMessage());
                body.setProperty("status", already.status());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(body);
            }
            case ListingReviewException.PhotosNotReady notReady -> respond(HttpStatus.CONFLICT, "listing_photos_not_ready", e);
        };
    }

        @ExceptionHandler(InvalidFilterException.class)
    ResponseEntity<ProblemDetail> invalidFilter(InvalidFilterException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of(e.field(), e.getMessage())));
    }

    private static ResponseEntity<ProblemDetail> respond(HttpStatus status, String code, RuntimeException e) {
        return ResponseEntity.status(status).body(problem(status, code, e.getMessage()));
    }

    private static ResponseEntity<ProblemDetail> withRetryAfter(String code, RuntimeException e, Duration retryAfter) {
        long seconds = Math.max(1, retryAfter.toSeconds());
        ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, code, e.getMessage());
        body.setProperty("retryAfterSeconds", seconds);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(body);
    }
}
