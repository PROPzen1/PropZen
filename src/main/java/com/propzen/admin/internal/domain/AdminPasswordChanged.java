package com.propzen.admin.internal.domain;

import com.propzen.notifications.Channel;
import com.propzen.notifications.Notifications;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Published when an admin's password changes; the SMS alert goes out only once the change is saved.
 */
record AdminPasswordChanged(String phone) {

    @Component
    static class Alerts {

        private final Notifications notifications;

        Alerts(Notifications notifications) {
            this.notifications = notifications;
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        void on(AdminPasswordChanged event) {
            notifications.sendPasswordChangedAlert(Channel.SMS, event.phone());
        }
    }
}
