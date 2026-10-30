package com.propzen.notifications.internal;

import com.propzen.notifications.internal.email.EmailSender;
import com.propzen.notifications.internal.sms.SmsSender;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import org.springframework.stereotype.Component;

@Component
class SendCodeJobHandler implements JobHandler<SendCodeJob> {

    private final SmsSender sms;
    private final EmailSender email;

    SendCodeJobHandler(SmsSender sms, EmailSender email) {
        this.sms = sms;
        this.email = email;
    }

    @Override
    public JobType<SendCodeJob> type() {
        return SendCodeJob.TYPE;
    }

    @Override
    public void handle(SendCodeJob job) {
        switch (job.channel()) {
            case SMS -> sms.send(job.to(), CodeMessages.smsText(job.code(), job.purpose()));
            case EMAIL -> email.send(job.to(), CodeMessages.emailSubject(job.purpose()), CodeMessages.emailText(job.code(), job.purpose()));
        }
    }
}
