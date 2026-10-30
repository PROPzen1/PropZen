package com.propzen.listings.internal.domain;

import com.propzen.identity.ContactRoutes;
import com.propzen.listings.ListingApproved;
import com.propzen.listings.ListingRejected;
import com.propzen.notifications.Notifications;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells dealers about review decisions on their listings, only once the decision is saved.
 */
@Component
class ListingDecisionAlerts {

    private final ContactRoutes contacts;
    private final Notifications notifications;

    ListingDecisionAlerts(ContactRoutes contacts, Notifications notifications) {
        this.contacts = contacts;
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ListingApproved event) {
        contacts.forAccount(event.dealerId())
                .ifPresent(route -> notifications.sendListingApproved(route.channel(), route.to(), event.title()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ListingRejected event) {
        contacts.forAccount(event.dealerId())
                .ifPresent(route -> notifications.sendListingRejected(route.channel(), route.to(), event.title(), event.reason()));
    }
}
