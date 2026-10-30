package com.propzen.identity.internal.domain;

import com.propzen.notifications.Channel;

/**
 * Published when a password changes. The alert is sent only after the change is saved, so nobody is told
 * about a change that was rolled back.
 */
record PasswordChanged(Channel channel, String to) {
}
