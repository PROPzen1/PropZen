package com.propzen.identity.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.identity.internal.domain.AuthException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Login and refresh errors as problem details. The {@code code} values are part of the API.
 */
@RestControllerAdvice(assignableTypes = AuthController.class)
class AuthExceptionHandler {

    @ExceptionHandler(AuthException.class)
    ResponseEntity<ProblemDetail> authFailed(AuthException e) {
        return switch (e) {
            case AuthException.InvalidCredentials invalid ->
                    respond(HttpStatus.UNAUTHORIZED, problem(HttpStatus.UNAUTHORIZED, "invalid_credentials", e.getMessage()));
            case AuthException.TooManyAttempts tooMany -> {
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts", e.getMessage());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                        .body(body);
            }
            case AuthException.AccountSuspended suspended ->
                    respond(HttpStatus.FORBIDDEN, problem(HttpStatus.FORBIDDEN, "account_suspended", e.getMessage()));
            case AuthException.SessionExpired expired ->
                    respond(HttpStatus.UNAUTHORIZED, problem(HttpStatus.UNAUTHORIZED, "session_expired", e.getMessage()));
            default -> throw e;
        };
    }

    private static ResponseEntity<ProblemDetail> respond(HttpStatus status, ProblemDetail body) {
        return ResponseEntity.status(status).body(body);
    }
}
