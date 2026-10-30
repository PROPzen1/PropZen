package com.propzen.identity.internal.domain;

import com.propzen.notifications.Notifications;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class PasswordChangedAlerts {

    private final Notifications notifications;

    PasswordChangedAlerts(Notifications notifications) {
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(PasswordChanged event) {
        notifications.sendPasswordChangedAlert(event.channel(), event.to());
    }
}
