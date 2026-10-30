package com.propzen.plans.internal.domain;

import com.propzen.identity.Dealers;
import com.propzen.plans.CurrentPlan;
import com.propzen.plans.DealerAction;
import com.propzen.plans.DealerPermission;
import com.propzen.plans.Plans;
import com.propzen.plans.internal.persistence.DealerSubscriptionRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PlanService implements Plans {

    private final DealerSubscriptionRepository subscriptions;
    private final Dealers dealers;

    PlanService(DealerSubscriptionRepository subscriptions, Dealers dealers) {
        this.subscriptions = subscriptions;
        this.dealers = dealers;
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPermission canDealer(long dealerAccountId, DealerAction action, int listingsInUse) {
        if (!dealers.isApproved(dealerAccountId)) {
            return new DealerPermission(DealerPermission.Outcome.NOT_APPROVED, null);
        }
        Optional<CurrentPlan> plan = currentPlan(dealerAccountId);
        if (plan.isEmpty()) {
            return new DealerPermission(DealerPermission.Outcome.NO_PLAN, null);
        }
        int limit = plan.get().listingLimit();
        return switch (action) {
            case POST_LISTING -> new DealerPermission(listingsInUse < limit
                    ? DealerPermission.Outcome.ALLOWED : DealerPermission.Outcome.LIMIT_REACHED, limit);
        };
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CurrentPlan> currentPlan(long dealerAccountId) {
        return subscriptions.findByDealerIdAndStatus(dealerAccountId, SubscriptionStatus.ACTIVE).map(PlanService::toCurrentPlan);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, CurrentPlan> currentPlans(Collection<Long> dealerAccountIds) {
        if (dealerAccountIds.isEmpty()) {
            return Map.of();
        }
        return subscriptions.findByDealerIdInAndStatus(dealerAccountIds, SubscriptionStatus.ACTIVE).stream()
                .collect(Collectors.toMap(DealerSubscription::dealerId, PlanService::toCurrentPlan));
    }

    private static CurrentPlan toCurrentPlan(DealerSubscription subscription) {
        return new CurrentPlan(subscription.plan().code(), subscription.plan().name(), subscription.plan().listingLimit(),
                subscription.startsAt(), subscription.endsAt().orElse(null));
    }
}
