package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import com.propzen.identity.DealerStatus;

import com.propzen.identity.Dealers;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read live on every check, so an approval takes effect immediately, not when a token is next renewed.
 * Both lookups are by primary key; a Redis cache can be added if dealer actions make this busy.
 */
@Service
class DealerApprovals implements Dealers {

    private final AccountRepository accounts;
    private final DealerProfileRepository dealerProfiles;

    DealerApprovals(AccountRepository accounts, DealerProfileRepository dealerProfiles) {
        this.accounts = accounts;
        this.dealerProfiles = dealerProfiles;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isApproved(long accountId) {
        boolean activeDealer = accounts.findById(accountId)
                .filter(account -> account.status() == AccountStatus.ACTIVE && account.hasRole(Role.DEALER))
                .isPresent();
        return activeDealer && dealerProfiles.findById(accountId)
                .filter(profile -> profile.status() == DealerStatus.APPROVED)
                .isPresent();
    }
}
