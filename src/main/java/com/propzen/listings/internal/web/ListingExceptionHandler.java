package com.propzen.listings.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.listings.internal.domain.ListingException;
import com.propzen.shared.web.ApiExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Listing errors as problem details. The {@code code} values are part of the API.
 */
@RestControllerAdvice(assignableTypes = DealerListingController.class)
class ListingExceptionHandler {

    @ExceptionHandler(ListingException.class)
    ResponseEntity<ProblemDetail> listingFailed(ListingException e) {
        return switch (e) {
            case ListingException.InvalidFields invalid -> ResponseEntity.badRequest().body(ApiExceptionHandler.fieldErrors(invalid.errors()));
            case ListingException.DealerNotApproved notApproved -> respond(HttpStatus.FORBIDDEN, "dealer_not_approved", e);
            case ListingException.NoPlan noPlan -> respond(HttpStatus.FORBIDDEN, "no_plan", e);
            case ListingException.LimitReached limit -> {
                ProblemDetail body = problem(HttpStatus.CONFLICT, "listing_limit_reached", e.getMessage());
                body.setProperty("limit", limit.limit());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(body);
            }
            case ListingException.NotFound notFound -> respond(HttpStatus.NOT_FOUND, "listing_not_found", e);
            case ListingException.NotEditable notEditable -> respond(HttpStatus.CONFLICT, "listing_not_editable", e);
            case ListingException.StatusChangeNotAllowed notAllowed -> {
                ProblemDetail body = problem(HttpStatus.CONFLICT, "listing_status_change_not_allowed", e.getMessage());
                body.setProperty("status", notAllowed.status());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(body);
            }
        };
    }

    private static ResponseEntity<ProblemDetail> respond(HttpStatus status, String code, RuntimeException e) {
        return ResponseEntity.status(status).body(problem(status, code, e.getMessage()));
    }
}
