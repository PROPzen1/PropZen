package com.propzen.admin.internal.web;

import com.propzen.identity.AccountDirectory;
import com.propzen.identity.AccountStatus;
import com.propzen.identity.DealerApplication;
import com.propzen.identity.DealerReviewException;
import com.propzen.identity.DealerReviews;
import com.propzen.identity.DealerSearch;
import com.propzen.identity.DealerStatus;
import com.propzen.identity.DealerSummary;
import com.propzen.plans.CurrentPlan;
import com.propzen.plans.Plans;
import com.propzen.shared.paging.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The dealer review queue. Decisions go through Identity's {@link DealerReviews}; the dealer status belongs there.
 */
@RestController
@RequestMapping("/api/v1/admin/dealers")
class AdminDealerController {

    private static final int MAX_PAGE = 100;

    private final DealerReviews reviews;
    private final AccountDirectory directory;
    private final Plans plans;

    AdminDealerController(DealerReviews reviews, AccountDirectory directory, Plans plans) {
        this.reviews = reviews;
        this.directory = directory;
        this.plans = plans;
    }

    /** Every dealer, any review status, with filters in the body; every filter is optional. */
    @PostMapping("/search")
    PageResult<DealerRow> search(@Valid @RequestBody DealerSearchRequest request) {
        ListFilters.checkRange(request.signedUpFrom(), request.signedUpTo());
        var search = new DealerSearch(
                ListFilters.text(request.search()),
                ListFilters.statuses(request.dealerStatus(), DealerStatus.class, EnumSet.allOf(DealerStatus.class)),
                ListFilters.statuses(request.status(), AccountStatus.class, Set.of(AccountStatus.ACTIVE)),
                ListFilters.startOf(request.signedUpFrom()),
                ListFilters.startOfDayAfter(request.signedUpTo()),
                ListFilters.sort(request.sort(), DealerSearch.Sort.class, DealerSearch.Sort.NEWEST),
                ListFilters.page(request.page()),
                ListFilters.size(request.size()));
        PageResult<DealerSummary> page = directory.searchDealers(search);
        Map<Long, CurrentPlan> plansByDealer = plans.currentPlans(page.items().stream().map(DealerSummary::accountId).toList());
        return page.map(dealer -> DealerRow.from(dealer, plansByDealer.get(dealer.accountId())));
    }

    /** Dealers waiting for review, oldest first. */
    @GetMapping("/pending")
    List<DealerApplicationResponse> pending(@RequestParam(defaultValue = "50") int limit) {
        return reviews.pending(Math.clamp(limit, 1, MAX_PAGE)).stream().map(DealerApplicationResponse::from).toList();
    }

    @GetMapping("/{dealerId}")
    DealerApplicationResponse get(@PathVariable long dealerId) {
        return DealerApplicationResponse.from(reviews.find(dealerId).orElseThrow(DealerReviewException.NotFound::new));
    }

    @PostMapping("/{dealerId}/approve")
    DealerApplicationResponse approve(@PathVariable long dealerId, @AuthenticationPrincipal Jwt jwt) {
        return DealerApplicationResponse.from(reviews.approve(dealerId, CurrentAdmin.from(jwt).adminId()));
    }

    @PostMapping("/{dealerId}/reject")
    DealerApplicationResponse reject(@PathVariable long dealerId, @Valid @RequestBody RejectRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        return DealerApplicationResponse.from(reviews.reject(dealerId, CurrentAdmin.from(jwt).adminId(), request.reason()));
    }

    /**
     * @param status          {@code pending_review}, {@code approved} or {@code rejected}
     * @param companyName     null if the dealer didn't give one
     * @param reviewedBy      the deciding admin's id; null while pending
     * @param rejectionReason only when rejected
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DealerApplicationResponse(long dealerId, String fullName, String email, String phone, String companyName,
                                     String reraNumber, String status, Instant submittedAt, Instant reviewedAt,
                                     Long reviewedBy, String rejectionReason) {

        static DealerApplicationResponse from(DealerApplication application) {
            return new DealerApplicationResponse(application.accountId(), application.fullName(), application.email(),
                    application.phone(), application.companyName(), application.reraNumber(),
                    application.status().name().toLowerCase(Locale.ROOT), application.submittedAt(), application.reviewedAt(),
                    application.reviewedBy(), application.rejectionReason());
        }
    }

    /**
     * @param search       part of the name, email, phone, company name or RERA number
     * @param dealerStatus {@code pending_review}, {@code approved}, {@code rejected}; default all three
     * @param status       account statuses; default {@code ["active"]}, so suspended and deleted are hidden
     * @param signedUpFrom first day, India time
     * @param signedUpTo   last day, India time (inclusive)
     * @param sort         {@code newest} (default), {@code oldest}, {@code name}, {@code submitted}
     * @param page         first page is 0
     * @param size         default 20, at most 100
     */
    record DealerSearchRequest(
            @Size(max = 100, message = "Search text can be at most 100 characters.") String search,
            List<@Pattern(regexp = "^(pending_review|approved|rejected)$", message = "Dealer status must be pending_review, approved or rejected.") String> dealerStatus,
            List<@Pattern(regexp = "^(active|suspended|deleted)$", message = "Status must be active, suspended or deleted.") String> status,
            LocalDate signedUpFrom,
            LocalDate signedUpTo,
            @Pattern(regexp = "^(newest|oldest|name|submitted)$", message = "Sort must be newest, oldest, name or submitted.") String sort,
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {
    }

    /**
     * @param plan the dealer's current plan; absent until they're approved
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DealerRow(long dealerId, String fullName, String email, String phone, String status, String companyName,
                     String reraNumber, String dealerStatus, Instant submittedAt, Instant reviewedAt, Long reviewedBy,
                     String rejectionReason, PlanRef plan, Instant signedUpAt, Instant lastLoginAt) {

        static DealerRow from(DealerSummary dealer, CurrentPlan plan) {
            return new DealerRow(dealer.accountId(), dealer.fullName(), dealer.email(), dealer.phone(),
                    dealer.status().name().toLowerCase(Locale.ROOT), dealer.companyName(), dealer.reraNumber(),
                    dealer.dealerStatus().name().toLowerCase(Locale.ROOT), dealer.submittedAt(), dealer.reviewedAt(),
                    dealer.reviewedBy(), dealer.rejectionReason(),
                    plan == null ? null : new PlanRef(plan.planCode(), plan.name()), dealer.signedUpAt(), dealer.lastLoginAt());
        }
    }

    record PlanRef(String code, String name) {
    }

    /**
     * @param reason shown to the dealer, so they know what to fix
     */
    record RejectRequest(
            @NotBlank(message = "Give the dealer a reason, so they know what to fix.")
            @Size(max = 500, message = "Keep the reason under 500 characters.")
            String reason) {
    }
}
