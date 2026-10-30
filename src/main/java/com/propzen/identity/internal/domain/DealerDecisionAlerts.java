package com.propzen.identity.internal.domain;

import com.propzen.identity.DealerApproved;
import com.propzen.identity.DealerRejected;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.notifications.Notifications;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells dealers about review decisions, only once the decision is saved.
 */
@Component
class DealerDecisionAlerts {

    private final AccountRepository accounts;
    private final AccountContacts contacts;
    private final Notifications notifications;

    DealerDecisionAlerts(AccountRepository accounts, AccountContacts contacts, Notifications notifications) {
        this.accounts = accounts;
        this.contacts = contacts;
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(DealerApproved event) {
        accounts.findById(event.dealerAccountId()).map(contacts::routeFor)
                .ifPresent(route -> notifications.sendDealerApproved(route.channel(), route.to()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(DealerRejected event) {
        accounts.findById(event.dealerAccountId()).map(contacts::routeFor)
                .ifPresent(route -> notifications.sendDealerRejected(route.channel(), route.to(), event.reason()));
    }
}
