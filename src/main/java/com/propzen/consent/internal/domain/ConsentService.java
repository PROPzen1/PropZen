package com.propzen.consent.internal.domain;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.consent.PolicyType;
import com.propzen.consent.internal.persistence.ConsentRepository;
import com.propzen.consent.internal.persistence.PolicyVersionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ConsentService implements Consents {

    private final PolicyVersionRepository policies;
    private final ConsentRepository consents;
    private final Clock clock;

    ConsentService(PolicyVersionRepository policies, ConsentRepository consents, Clock clock) {
        this.policies = policies;
        this.consents = consents;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Policy> currentPolicies() {
        return currentVersions().values().stream()
                .sorted(Comparator.comparing(PolicyVersion::type))
                .map(PolicyVersion::toPolicy)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean areExactlyCurrent(Collection<Long> policyVersionIds) {
        var currentIds = currentVersions().values().stream().map(PolicyVersion::id).collect(Collectors.toSet());
        return policyVersionIds.size() == currentIds.size() && new HashSet<>(policyVersionIds).equals(currentIds);
    }

    @Override
    @Transactional
    public void recordAcceptance(long accountId, Collection<Long> policyVersionIds, Instant givenAt, String ipAddress) {
        consents.saveAll(policyVersionIds.stream()
                .map(policyVersionId -> Consent.given(accountId, policyVersionId, givenAt, ipAddress))
                .toList());
    }

    // For each policy type, the newest version already in effect.
    private Map<PolicyType, PolicyVersion> currentVersions() {
        BinaryOperator<PolicyVersion> newer = (a, b) -> a.effectiveFrom().isAfter(b.effectiveFrom()) ? a : b;
        return policies.findByEffectiveFromLessThanEqual(Instant.now(clock)).stream()
                .collect(Collectors.toMap(PolicyVersion::type, version -> version, newer));
    }
}
