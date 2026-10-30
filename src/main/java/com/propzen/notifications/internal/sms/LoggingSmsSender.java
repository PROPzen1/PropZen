package com.propzen.notifications.internal.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Development stand-in: writes the SMS to the log instead of sending it. Only active when
 * {@code propzen.notifications.sms.provider=log}, which is set for local development and tests only.
 */
@Component
@ConditionalOnProperty(name = "propzen.notifications.sms.provider", havingValue = "log")
class LoggingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

    @Override
    public void send(String to, String text) {
        log.info("[FAKE SMS, not sent] to {}: {}", to, text);
    }
}
