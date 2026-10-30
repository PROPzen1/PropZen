package com.propzen.identity.internal.domain;

import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountViews {

    private final AccountRepository accounts;
    private final DealerProfileRepository dealerProfiles;

    public AccountViews(AccountRepository accounts, DealerProfileRepository dealerProfiles) {
        this.accounts = accounts;
        this.dealerProfiles = dealerProfiles;
    }

    @Transactional(readOnly = true)
    public AccountView of(long accountId) {
        Account account = accounts.findById(accountId).orElseThrow();
        var roles = account.roles().stream()
                .map(grant -> grant.role().name().toLowerCase(Locale.ROOT))
                .sorted()
                .toList();
        Optional<DealerProfile> dealerProfile = account.hasRole(Role.DEALER) ? dealerProfiles.findById(accountId) : Optional.empty();
        return new AccountView(account.id(), account.fullName(), roles,
                dealerProfile.map(DealerProfile::status),
                dealerProfile.flatMap(DealerProfile::rejectionReason));
    }
}
