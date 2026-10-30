package com.propzen.search.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.listings.PublicListings;
import com.propzen.shared.web.ApiExceptionHandler;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = SearchController.class)
class SearchExceptionHandler {

    @ExceptionHandler(SearchException.class)
    ResponseEntity<ProblemDetail> failed(SearchException e) {
        return switch (e) {
            case SearchException.NotFound notFound ->
                    ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND, "listing_not_found", e.getMessage()));
            case SearchException.InvalidSearch invalid -> ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(invalid.errors()));
            case SearchException.TooManyRequests tooMany -> {
                long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
                ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests", e.getMessage());
                body.setProperty("retryAfterSeconds", seconds);
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(body);
            }
        };
    }

    @ExceptionHandler(PublicListings.InvalidCursorException.class)
    ResponseEntity<ProblemDetail> invalidCursor(PublicListings.InvalidCursorException e) {
        return ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(Map.of("cursor", e.getMessage())));
    }
}
