package com.propzen.notifications.internal;

import com.propzen.notifications.NewLeadAlert;
import com.propzen.notifications.internal.email.EmailSender;
import com.propzen.notifications.internal.sms.SmsSender;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import org.springframework.stereotype.Component;

/**
 * Sends "new enquiry" messages. SMS text must later match a template registered for DLT.
 */
@Component
class LeadAlertJobHandler implements JobHandler<LeadAlertJob> {

    private final SmsSender sms;
    private final EmailSender email;

    LeadAlertJobHandler(SmsSender sms, EmailSender email) {
        this.sms = sms;
        this.email = email;
    }

    @Override
    public JobType<LeadAlertJob> type() {
        return LeadAlertJob.TYPE;
    }

    @Override
    public void handle(LeadAlertJob job) {
        NewLeadAlert lead = job.lead();
        switch (job.channel()) {
            case SMS -> sms.send(job.to(), smsText(lead));
            case EMAIL -> email.send(job.to(), "New enquiry on Propzen: " + lead.listingTitle(), emailText(lead));
        }
    }

    static String smsText(NewLeadAlert lead) {
        return "New enquiry for \"%s\" from %s, %s. Log in to Propzen for details."
                .formatted(lead.listingTitle(), lead.customerName(), lead.customerPhone());
    }

    static String emailText(NewLeadAlert lead) {
        return """
                You have a new enquiry for "%s".

                From: %s
                Phone: %s
                Email: %s
                %s
                Log in to Propzen to see all your enquiries.
                """.formatted(lead.listingTitle(), lead.customerName(), lead.customerPhone(), lead.customerEmail(),
                lead.message() == null ? "" : "\nMessage:\n" + lead.message() + "\n");
    }
}
