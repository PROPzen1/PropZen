package com.propzen.notifications.internal;

import com.propzen.notifications.Channel;
import com.propzen.queue.JobType;

/**
 * A queued alert about the person's own account.
 *
 * @param reason       only for rejections: the admin's reason
 * @param listingTitle only for listing decisions
 */
record AccountAlertJob(Channel channel, String to, Kind kind, String reason, String listingTitle) {

    static final JobType<AccountAlertJob> TYPE = new JobType<>("notifications-account-alert", AccountAlertJob.class);

    enum Kind {
        PASSWORD_CHANGED,
        DEALER_APPROVED,
        DEALER_REJECTED,
        LISTING_APPROVED,
        LISTING_REJECTED
    }

    // Keeps the phone or email out of logs and error reports if the job is ever printed.
    @Override
    public String toString() {
        return "AccountAlertJob[channel=" + channel + ", kind=" + kind + "]";
    }
}
