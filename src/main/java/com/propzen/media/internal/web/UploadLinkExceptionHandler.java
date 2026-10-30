package com.propzen.media.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.media.internal.domain.UploadLinkException;
import com.propzen.shared.web.ApiExceptionHandler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = UploadLinkController.class)
class UploadLinkExceptionHandler {

    @ExceptionHandler(UploadLinkException.class)
    ResponseEntity<ProblemDetail> failed(UploadLinkException e) {
        return switch (e) {
            case UploadLinkException.DealerNotApproved notApproved ->
                    ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem(HttpStatus.FORBIDDEN, "dealer_not_approved", e.getMessage()));
            case UploadLinkException.InvalidFiles invalid -> ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(invalid.errors()));
            case UploadLinkException.TooManyRequests tooMany -> {
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", e.getMessage());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(body);
            }
        };
    }
}
