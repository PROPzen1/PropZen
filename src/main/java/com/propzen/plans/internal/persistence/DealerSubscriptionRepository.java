package com.propzen.plans.internal.persistence;

import com.propzen.plans.internal.domain.DealerSubscription;
import com.propzen.plans.internal.domain.SubscriptionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DealerSubscriptionRepository extends JpaRepository<DealerSubscription, Long> {

    /** Served by the (dealer_id, status, ends_at) index; at most one active row exists per dealer. */
    Optional<DealerSubscription> findByDealerIdAndStatus(long dealerId, SubscriptionStatus status);

    List<DealerSubscription> findByDealerIdInAndStatus(Collection<Long> dealerIds, SubscriptionStatus status);
}
