package com.propzen.identity.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.shared.phone.InvalidPhoneNumberException;
import com.propzen.identity.internal.domain.InvalidReraNumberException;
import com.propzen.identity.internal.domain.SignupException;
import com.propzen.identity.internal.domain.SignupException.AlreadyRegistered;
import com.propzen.shared.web.ApiExceptionHandler;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Sign-up errors as problem details. The {@code code} values are part of the API: the UI switches on them.
 */
@RestControllerAdvice(assignableTypes = SignupController.class)
class SignupExceptionHandler {

    @ExceptionHandler(InvalidPhoneNumberException.class)
    ResponseEntity<ProblemDetail> invalidPhone(InvalidPhoneNumberException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of("mobile", e.getMessage())));
    }

    @ExceptionHandler(InvalidReraNumberException.class)
    ResponseEntity<ProblemDetail> invalidReraNumber(InvalidReraNumberException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of("reraNumber", e.getMessage())));
    }

    @ExceptionHandler(SignupException.class)
    ResponseEntity<ProblemDetail> signupFailed(SignupException e) {
        return switch (e) {
            case AlreadyRegistered taken -> {
                ProblemDetail body = problem(HttpStatus.CONFLICT, "already_registered", e.getMessage());
                switch (taken.field()) {
                    case MOBILE -> body.setProperty("errors", Map.of("mobile", e.getMessage()));
                    case EMAIL -> body.setProperty("errors", Map.of("email", e.getMessage()));
                    case MOBILE_OR_EMAIL -> { }
                }
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(body);
            }
            case SignupException.PoliciesChanged changed ->
                    ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT, "policies_changed", e.getMessage()));
            case SignupException.TooManyRequests tooMany -> {
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", e.getMessage());
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                        .body(body);
            }
            case SignupException.Expired expired ->
                    ResponseEntity.status(HttpStatus.GONE).body(problem(HttpStatus.GONE, "signup_expired", e.getMessage()));
            case SignupException.WrongCode wrong -> {
                ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "wrong_code", e.getMessage());
                body.setProperty("attemptsLeft", wrong.attemptsLeft());
                yield ResponseEntity.badRequest().body(body);
            }
            case SignupException.TooManyAttempts tooManyAttempts ->
                    ResponseEntity.status(HttpStatus.GONE).body(problem(HttpStatus.GONE, "too_many_attempts", e.getMessage()));
            default -> throw e;
        };
    }
}
