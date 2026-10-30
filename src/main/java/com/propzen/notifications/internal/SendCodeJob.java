package com.propzen.notifications.internal;

import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.queue.JobType;

/**
 * A queued request to send a one-time code.
 */
record SendCodeJob(Channel channel, String to, String code, CodePurpose purpose) {

    static final JobType<SendCodeJob> TYPE = new JobType<>("notifications-send-code", SendCodeJob.class);

    // Keeps the code out of logs and error reports if the job is ever printed.
    @Override
    public String toString() {
        return "SendCodeJob[channel=" + channel + ", purpose=" + purpose + "]";
    }
}
