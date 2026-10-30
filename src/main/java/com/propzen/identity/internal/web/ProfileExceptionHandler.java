package com.propzen.identity.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.identity.internal.domain.InvalidReraNumberException;
import com.propzen.identity.internal.domain.ProfileUpdateException;
import com.propzen.shared.web.ApiExceptionHandler;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Profile errors for customers and dealers, in the standard format.
 */
@RestControllerAdvice(assignableTypes = {CustomerProfileController.class, DealerProfileController.class})
class ProfileExceptionHandler {

    @ExceptionHandler(ProfileUpdateException.class)
    ResponseEntity<ProblemDetail> profileFailed(ProfileUpdateException e) {
        return switch (e) {
            case ProfileUpdateException.InvalidField invalid ->
                    ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of(invalid.field(), e.getMessage())));
            case ProfileUpdateException.ApprovedProfileLocked locked ->
                    ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT, "approved_profile_locked", e.getMessage()));
            case ProfileUpdateException.NoSuchProfile none ->
                    ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem(HttpStatus.FORBIDDEN, "forbidden", e.getMessage()));
            default -> throw e;
        };
    }

    @ExceptionHandler(InvalidReraNumberException.class)
    ResponseEntity<ProblemDetail> invalidReraNumber(InvalidReraNumberException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of("reraNumber", e.getMessage())));
    }
}
