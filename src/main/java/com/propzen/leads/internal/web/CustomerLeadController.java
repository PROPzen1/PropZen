package com.propzen.leads.internal.web;

import com.propzen.leads.internal.domain.Enquiries;
import com.propzen.leads.internal.domain.LeadInboxes;
import com.propzen.leads.internal.domain.LeadInboxes.CustomerLead;
import com.propzen.shared.paging.PageResult;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customers contacting dealers, and their own enquiries. Customers never see the dealer's phone or email; the
 * dealer gets the customer's and calls back.
 */
@RestController
class CustomerLeadController {

    private final Enquiries enquiries;
    private final LeadInboxes inboxes;

    CustomerLeadController(Enquiries enquiries, LeadInboxes inboxes) {
        this.enquiries = enquiries;
        this.inboxes = inboxes;
    }

    /** "Contact dealer" on a live listing. Sending the same {@code requestId} again returns the same enquiry. */
    @PostMapping("/api/v1/listings/{listingId}/leads")
    SentResponse contact(@AuthenticationPrincipal Jwt jwt, @PathVariable long listingId, @Valid @RequestBody ContactRequest request) {
        String message = request.message() == null || request.message().isBlank() ? null : request.message().strip();
        Enquiries.Sent sent = enquiries.send(CurrentUser.from(jwt).accountId(), listingId, request.requestId(), message);
        return new SentResponse(sent.lead().id(), listingId, sent.alreadyContacted(), sent.lead().createdAt(),
                sent.alreadyContacted() ? "You already contacted this dealer about this listing recently. They'll get back to you."
                        : "Your enquiry was sent. The dealer will contact you soon.");
    }

    @PostMapping("/api/v1/customer/leads/search")
    PageResult<CustomerLead> myEnquiries(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PageRequestBody request) {
        return inboxes.customerEnquiries(CurrentUser.from(jwt).accountId(), request.page() == null ? 0 : request.page(),
                request.size() == null ? 20 : request.size());
    }

    /**
     * @param requestId   made once per "Contact dealer" tap by the app (for example a UUID); resending it never makes a
     *                    second enquiry
     * @param message     optional
     * @param shareContact must be true: the customer agrees their name, phone and email are shared with this dealer
     */
    record ContactRequest(
            @NotNull(message = "Missing request id.")
            @Pattern(regexp = "^[A-Za-z0-9-]{8,64}$", message = "The request id must be 8 to 64 letters, digits or dashes.")
            String requestId,

            @Size(max = 1000, message = "Keep the message under 1000 characters.")
            String message,

            @NotNull(message = "Please agree to share your contact details with the dealer.")
            @AssertTrue(message = "Please agree to share your contact details with the dealer.")
            Boolean shareContact) {
    }

    /**
     * @param alreadyContacted the customer enquired about this listing in the last 7 days; this is that enquiry, and
     *                         the dealer wasn't messaged again
     */
    record SentResponse(long leadId, long listingId, boolean alreadyContacted, Instant sentAt, String message) {
    }

    record PageRequestBody(
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {
    }
}
