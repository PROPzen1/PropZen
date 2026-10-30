package com.propzen.notifications.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;

/**
 * Queues codes through the real queue (ElasticMQ must be running) and checks the fake senders write them out.
 */
// Own queue names, so workers left running by other test classes can't take this test's jobs.
@SpringBootTest(properties = {"propzen.queue.workers-enabled=true", "propzen.queue.name-prefix=propzen-test-notifications-"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class NotificationsIT {

    @Autowired
    private Notifications notifications;

    @Test
    void sendsSignUpCodesBySms(CapturedOutput output) {
        String code = uniqueCode();

        notifications.sendOneTimeCode(Channel.SMS, "+919876543210", code, CodePurpose.SIGN_UP);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(output.getOut())
                .contains("[FAKE SMS, not sent] to +919876543210: " + code + " is your Propzen sign-up code."));
    }

    @Test
    void sendsLoginCodesByEmail(CapturedOutput output) {
        String code = uniqueCode();

        notifications.sendOneTimeCode(Channel.EMAIL, "asha@example.com", code, CodePurpose.LOGIN);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(output.getOut())
                .contains("[FAKE EMAIL, not sent] to asha@example.com | Your Propzen login code")
                .contains("Your Propzen login code is " + code));
    }

    @Test
    void sendsPasswordChangedAlerts(CapturedOutput output) {
        String phone = "+9198" + (10_000_000 + Math.floorMod(UUID.randomUUID().hashCode(), 89_999_999));

        notifications.sendPasswordChangedAlert(Channel.SMS, phone);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(output.getOut())
                .contains("[FAKE SMS, not sent] to " + phone + ": Your Propzen password was just changed"));
    }

    @Test
    void neverPrintsTheCodeWhenTheJobItselfIsLogged() {
        var job = new SendCodeJob(Channel.SMS, "+919876543210", "482913", CodePurpose.SIGN_UP);

        assertThat(job.toString()).doesNotContain("482913").doesNotContain("+919876543210");
    }

    // Unique per run, so output left over from earlier runs can't make the test pass by accident.
    private static String uniqueCode() {
        return String.valueOf(100_000 + Math.floorMod(UUID.randomUUID().hashCode(), 900_000));
    }
}
