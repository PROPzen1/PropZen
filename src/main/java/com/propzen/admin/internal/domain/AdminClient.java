package com.propzen.admin.internal.domain;

/**
 * Where an admin request came from, recorded on the admin session.
 */
public record AdminClient(String ipAddress, String userAgent) {

    private static final int MAX_USER_AGENT = 300;

    public AdminClient {
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }
    }
}
