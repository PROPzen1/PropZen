package com.propzen.notifications.internal;

import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.NewLeadAlert;
import com.propzen.notifications.Notifications;
import com.propzen.queue.JobQueue;
import org.springframework.stereotype.Service;

@Service
class QueuedNotifications implements Notifications {

    private final JobQueue jobs;

    QueuedNotifications(JobQueue jobs) {
        this.jobs = jobs;
    }

    @Override
    public void sendOneTimeCode(Channel channel, String to, String code, CodePurpose purpose) {
        jobs.send(SendCodeJob.TYPE, new SendCodeJob(channel, to, code, purpose));
    }

    @Override
    public void sendPasswordChangedAlert(Channel channel, String to) {
        jobs.send(AccountAlertJob.TYPE, new AccountAlertJob(channel, to, AccountAlertJob.Kind.PASSWORD_CHANGED, null, null));
    }

    @Override
    public void sendDealerApproved(Channel channel, String to) {
        jobs.send(AccountAlertJob.TYPE, new AccountAlertJob(channel, to, AccountAlertJob.Kind.DEALER_APPROVED, null, null));
    }

    @Override
    public void sendDealerRejected(Channel channel, String to, String reason) {
        jobs.send(AccountAlertJob.TYPE, new AccountAlertJob(channel, to, AccountAlertJob.Kind.DEALER_REJECTED, reason, null));
    }

    @Override
    public void sendListingApproved(Channel channel, String to, String listingTitle) {
        jobs.send(AccountAlertJob.TYPE, new AccountAlertJob(channel, to, AccountAlertJob.Kind.LISTING_APPROVED, null, listingTitle));
    }

    @Override
    public void sendListingRejected(Channel channel, String to, String listingTitle, String reason) {
        jobs.send(AccountAlertJob.TYPE, new AccountAlertJob(channel, to, AccountAlertJob.Kind.LISTING_REJECTED, reason, listingTitle));
    }

    @Override
    public void sendNewLead(Channel channel, String to, NewLeadAlert lead) {
        jobs.send(LeadAlertJob.TYPE, new LeadAlertJob(channel, to, lead));
    }
}
