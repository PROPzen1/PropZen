package com.propzen.notifications.internal;

import com.propzen.notifications.Channel;
import com.propzen.notifications.NewLeadAlert;
import com.propzen.queue.JobType;

/**
 * A queued "new enquiry" message to a dealer.
 */
record LeadAlertJob(Channel channel, String to, NewLeadAlert lead) {

    static final JobType<LeadAlertJob> TYPE = new JobType<>("notifications-lead-alert", LeadAlertJob.class);

    // Keeps phone numbers and emails out of logs and error reports if the job is ever printed.
    @Override
    public String toString() {
        return "LeadAlertJob[channel=" + channel + "]";
    }
}
