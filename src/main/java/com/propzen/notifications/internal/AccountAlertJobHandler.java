package com.propzen.notifications.internal;

import com.propzen.notifications.internal.email.EmailSender;
import com.propzen.notifications.internal.sms.SmsSender;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import org.springframework.stereotype.Component;

@Component
class AccountAlertJobHandler implements JobHandler<AccountAlertJob> {

    private final SmsSender sms;
    private final EmailSender email;

    AccountAlertJobHandler(SmsSender sms, EmailSender email) {
        this.sms = sms;
        this.email = email;
    }

    @Override
    public JobType<AccountAlertJob> type() {
        return AccountAlertJob.TYPE;
    }

    @Override
    public void handle(AccountAlertJob job) {
        switch (job.channel()) {
            case SMS -> sms.send(job.to(), AlertMessages.sms(job));
            case EMAIL -> email.send(job.to(), AlertMessages.emailSubject(job), AlertMessages.emailText(job));
        }
    }
}
