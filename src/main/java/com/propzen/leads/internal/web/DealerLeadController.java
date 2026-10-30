package com.propzen.leads.internal.web;

import com.propzen.leads.internal.domain.LeadInboxes;
import com.propzen.leads.internal.domain.LeadInboxes.DealerInboxSearch;
import com.propzen.leads.internal.domain.LeadInboxes.DealerLead;
import com.propzen.leads.internal.domain.LeadInboxes.InboxSummary;
import com.propzen.shared.paging.PageResult;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The dealer's lead inbox. Only the listing's dealer ever sees a lead.
 */
@RestController
@RequestMapping("/api/v1/dealer/leads")
class DealerLeadController {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final LeadInboxes inboxes;

    DealerLeadController(LeadInboxes inboxes) {
        this.inboxes = inboxes;
    }

    /** Newest first. */
    @PostMapping("/search")
    PageResult<DealerLead> search(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InboxRequest request) {
        if (request.receivedFrom() != null && request.receivedTo() != null && request.receivedFrom().isAfter(request.receivedTo())) {
            throw new InvalidRequestException(Map.of("receivedTo", "The end date can't be before the start date."));
        }
        return inboxes.dealerInbox(CurrentUser.from(jwt).accountId(), new DealerInboxSearch(request.listingId(),
                Boolean.TRUE.equals(request.unseenOnly()),
                request.receivedFrom() == null ? null : request.receivedFrom().atStartOfDay(INDIA).toInstant(),
                request.receivedTo() == null ? null : request.receivedTo().plusDays(1).atStartOfDay(INDIA).toInstant(),
                request.page() == null ? 0 : request.page(), request.size() == null ? 20 : request.size()));
    }

    /** For a "3 new" badge. Declared before {id} so "summary" isn't read as an id. */
    @GetMapping("/summary")
    InboxSummary summary(@AuthenticationPrincipal Jwt jwt) {
        return inboxes.dealerSummary(CurrentUser.from(jwt).accountId());
    }

    /** One lead; opening it the first time marks it seen. */
    @GetMapping("/{leadId}")
    DealerLead open(@AuthenticationPrincipal Jwt jwt, @PathVariable long leadId) {
        return inboxes.dealerOpen(CurrentUser.from(jwt).accountId(), leadId);
    }

    /**
     * @param receivedFrom first day, India time
     * @param receivedTo   last day, India time (inclusive)
     */
    record InboxRequest(
            @Positive(message = "Unknown listing.") Long listingId,
            Boolean unseenOnly,
            LocalDate receivedFrom,
            LocalDate receivedTo,
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {
    }
}
