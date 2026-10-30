package com.propzen.plans.internal.domain;

import com.propzen.identity.DealerApproved;
import com.propzen.plans.internal.persistence.DealerSubscriptionRepository;
import com.propzen.plans.internal.persistence.PlanRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Every approved dealer starts on the Free plan. Runs inside the approval's own transaction: the approval and the
 * subscription are saved together or not at all, so there is never an approved dealer without a plan.
 */
@Component
class FreePlanOnApproval {

    private final PlanRepository plans;
    private final DealerSubscriptionRepository subscriptions;

    FreePlanOnApproval(PlanRepository plans, DealerSubscriptionRepository subscriptions) {
        this.plans = plans;
        this.subscriptions = subscriptions;
    }

    @EventListener
    void on(DealerApproved event) {
        // Already on a plan (for example the same event handled twice): nothing to do.
        if (subscriptions.findByDealerIdAndStatus(event.dealerAccountId(), SubscriptionStatus.ACTIVE).isPresent()) {
            return;
        }
        Plan free = plans.findByCode(Plan.FREE).orElseThrow(() -> new IllegalStateException("The Free plan is missing"));
        subscriptions.save(DealerSubscription.start(event.dealerAccountId(), free, event.approvedAt()));
    }
}
