package com.propzen.notifications.internal.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Development stand-in: writes the email to the log instead of sending it. Only active when
 * {@code propzen.notifications.email.provider=log}, which is set for local development and tests only.
 */
@Component
@ConditionalOnProperty(name = "propzen.notifications.email.provider", havingValue = "log")
class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(String to, String subject, String text) {
        log.info("[FAKE EMAIL, not sent] to {} | {}\n{}", to, subject, text);
    }
}
