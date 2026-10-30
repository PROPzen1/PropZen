package com.propzen.identity.internal.domain;

import com.propzen.identity.DealerStatus;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A dealer viewing and editing their own profile. Once approved, the whole profile is locked; email and phone never
 * change. The plan is on its own endpoint: Plans depends on Identity, so Identity doesn't read from Plans.
 */
@Service
public class DealerProfiles {

    private final AccountRepository accounts;
    private final DealerProfileRepository dealerProfiles;
    private final Clock clock;

    public DealerProfiles(AccountRepository accounts, DealerProfileRepository dealerProfiles, Clock clock) {
        this.accounts = accounts;
        this.dealerProfiles = dealerProfiles;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public View view(long accountId) {
        Account account = accounts.findById(accountId).filter(a -> a.hasRole(Role.DEALER))
                .orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("dealer"));
        DealerProfile profile = dealerProfiles.findById(accountId).orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("dealer"));
        return new View(account.id(), account.fullName(), account.email(), account.emailVerifiedAt().isPresent(),
                account.phone(), account.phoneVerifiedAt().isPresent(), profile.companyName().orElse(null),
                profile.reraNumber(), profile.status(), profile.submittedAt(), profile.reviewedAt().orElse(null),
                profile.rejectionReason().orElse(null), account.createdAt(), account.lastLoginAt().orElse(null));
    }

    /**
     * Saves the editable fields: the whole form, as sent. A rejected dealer goes back into the review queue; a pending
     * one keeps their place.
     *
     * @throws InvalidReraNumberException                  if the RERA number isn't acceptable
     * @throws ProfileUpdateException.ApprovedProfileLocked if the dealer is already approved
     */
    @Transactional
    public View update(long accountId, String fullName, String companyName, String reraNumber) {
        DealerDetails details = DealerDetails.tidy(companyName, reraNumber);
        Account account = accounts.findById(accountId).filter(a -> a.hasRole(Role.DEALER))
                .orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("dealer"));
        DealerProfile profile = dealerProfiles.findById(accountId).orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("dealer"));
        if (profile.status() == DealerStatus.APPROVED) {
            throw new ProfileUpdateException.ApprovedProfileLocked();
        }
        account.rename(Names.tidy(fullName));
        profile.updateDetails(details.companyName(), details.reraNumber(), Instant.now(clock));
        dealerProfiles.flush();
        return view(accountId);
    }

    /**
     * @param status          the admin review: pending_review, approved or rejected
     * @param rejectionReason only when rejected
     */
    public record View(long accountId, String fullName, String email, boolean emailVerified, String phone,
                       boolean phoneVerified, String companyName, String reraNumber, DealerStatus status,
                       Instant submittedAt, Instant reviewedAt, String rejectionReason, Instant signedUpAt,
                       Instant lastLoginAt) {
    }
}
