package com.propzen.identity.internal.domain;

import com.propzen.identity.DealerApplication;
import com.propzen.identity.DealerApproved;
import com.propzen.identity.DealerRejected;
import com.propzen.identity.DealerReviewException;
import com.propzen.identity.DealerReviews;
import com.propzen.identity.DealerStatus;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DealerReviewService implements DealerReviews {

    private final DealerProfileRepository dealerProfiles;
    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DealerReviewService(DealerProfileRepository dealerProfiles, AccountRepository accounts,
                        ApplicationEventPublisher events, Clock clock) {
        this.dealerProfiles = dealerProfiles;
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DealerApplication> pending(int limit) {
        return dealerProfiles.findByStatusOrderBySubmittedAtAsc(DealerStatus.PENDING_REVIEW, Limit.of(limit)).stream()
                .map(this::toApplication)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DealerApplication> find(long dealerAccountId) {
        return dealerProfiles.findById(dealerAccountId).map(this::toApplication);
    }

    @Override
    @Transactional
    public DealerApplication approve(long dealerAccountId, long adminId) {
        DealerProfile profile = dealerProfiles.findById(dealerAccountId).orElseThrow(DealerReviewException.NotFound::new);
        Instant now = Instant.now(clock);
        profile.approve(adminId, now);
        events.publishEvent(new DealerApproved(dealerAccountId, adminId, now));
        return toApplication(profile);
    }

    @Override
    @Transactional
    public DealerApplication reject(long dealerAccountId, long adminId, String reason) {
        DealerProfile profile = dealerProfiles.findById(dealerAccountId).orElseThrow(DealerReviewException.NotFound::new);
        Instant now = Instant.now(clock);
        profile.reject(adminId, reason.strip(), now);
        events.publishEvent(new DealerRejected(dealerAccountId, adminId, reason.strip(), now));
        return toApplication(profile);
    }

    private DealerApplication toApplication(DealerProfile profile) {
        Account account = accounts.findById(profile.accountId()).orElseThrow();
        return new DealerApplication(account.id(), account.fullName(), account.email(), account.phone(),
                profile.companyName().orElse(null), profile.reraNumber(), profile.status(), profile.submittedAt(),
                profile.reviewedAt().orElse(null), profile.reviewedBy().orElse(null), profile.rejectionReason().orElse(null));
    }
}
