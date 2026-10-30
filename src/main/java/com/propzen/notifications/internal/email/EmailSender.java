package com.propzen.notifications.internal.email;

/**
 * Sends one email. Implementations wrap a provider; which one is used is set by
 * {@code propzen.notifications.email.provider}.
 */
public interface EmailSender {

    void send(String to, String subject, String text);
}
