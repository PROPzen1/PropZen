package com.propzen.notifications.internal.sms;

/**
 * Sends one SMS. Implementations wrap a provider; which one is used is set by
 * {@code propzen.notifications.sms.provider}.
 */
public interface SmsSender {

    /**
     * @param to phone in international format
     */
    void send(String to, String text);
}
