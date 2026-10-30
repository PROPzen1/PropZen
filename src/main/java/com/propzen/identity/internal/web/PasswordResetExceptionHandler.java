package com.propzen.identity.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.identity.internal.domain.ResetException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Password reset errors as problem details; the same codes as sign-up where the meaning is the same.
 */
@RestControllerAdvice(assignableTypes = PasswordResetController.class)
class PasswordResetExceptionHandler {

    @ExceptionHandler(ResetException.class)
    ResponseEntity<ProblemDetail> resetFailed(ResetException e) {
        return switch (e) {
            case ResetException.TooManyRequests tooMany -> {
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", e.getMessage());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                        .body(body);
            }
            case ResetException.WrongCode wrong -> {
                ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "wrong_code", e.getMessage());
                body.setProperty("attemptsLeft", wrong.attemptsLeft());
                yield ResponseEntity.badRequest().body(body);
            }
            case ResetException.TooManyAttempts tooManyAttempts ->
                    ResponseEntity.status(HttpStatus.GONE).body(problem(HttpStatus.GONE, "too_many_attempts", e.getMessage()));
            case ResetException.Expired expired ->
                    ResponseEntity.status(HttpStatus.GONE).body(problem(HttpStatus.GONE, "reset_expired", e.getMessage()));
            default -> throw e;
        };
    }
}
