package com.propzen.identity.internal.domain;

import com.propzen.identity.PublicDealers;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PublicDealerDirectory implements PublicDealers {

    private final DealerProfileRepository profiles;

    PublicDealerDirectory(DealerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PublicDealer> find(Collection<Long> dealerIds) {
        if (dealerIds.isEmpty()) {
            return Map.of();
        }
        return profiles.findWithAccountByAccountIdIn(dealerIds).stream().collect(Collectors.toMap(DealerProfile::accountId,
                profile -> new PublicDealer(profile.account().fullName(), profile.companyName().orElse(null))));
    }
}
