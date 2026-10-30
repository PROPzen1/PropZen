package com.propzen.notifications.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.propzen.notifications.Channel;
import org.junit.jupiter.api.Test;

class AlertMessagesTests {

    @Test
    void aRejectionReasonEndingInAFullStopDoesntGetTwo() {
        var job = new AccountAlertJob(Channel.SMS, "+919876500201", AccountAlertJob.Kind.LISTING_REJECTED,
                "Please add at least 4 clear photos of the flat. ", "3 BHK near Golf Course Road");

        assertThat(AlertMessages.sms(job)).isEqualTo("Your Propzen listing \"3 BHK near Golf Course Road\" wasn't approved: "
                + "Please add at least 4 clear photos of the flat. Log in to fix it and resubmit.");
    }

    @Test
    void dealerRejectionsToo() {
        var job = new AccountAlertJob(Channel.SMS, "+919876500201", AccountAlertJob.Kind.DEALER_REJECTED, "RERA number not found...", null);

        assertThat(AlertMessages.sms(job)).contains("not found. Log in");
    }
}
