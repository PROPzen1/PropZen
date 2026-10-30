package com.propzen.leads.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.leads.internal.domain.LeadException;
import com.propzen.shared.web.ApiExceptionHandler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {CustomerLeadController.class, DealerLeadController.class})
class LeadExceptionHandler {

    @ExceptionHandler(LeadException.class)
    ResponseEntity<ProblemDetail> failed(LeadException e) {
        return switch (e) {
            case LeadException.NotFound notFound -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(problem(HttpStatus.NOT_FOUND, notFound.what() + "_not_found", e.getMessage()));
            case LeadException.OwnListing own -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(problem(HttpStatus.CONFLICT, "own_listing", e.getMessage()));
            case LeadException.TooManyRequests tooMany -> {
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", e.getMessage());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(body);
            }
        };
    }

    @ExceptionHandler(InvalidRequestException.class)
    ResponseEntity<ProblemDetail> invalid(InvalidRequestException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(e.errors()));
    }
}
