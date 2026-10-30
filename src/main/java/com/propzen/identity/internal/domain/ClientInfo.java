package com.propzen.identity.internal.domain;

/**
 * Where a request came from, recorded on the session for the active-sessions screen and investigations.
 *
 * @param userAgent the browser's User-Agent header, cut to a sensible length
 */
public record ClientInfo(String ipAddress, String userAgent) {

    private static final int MAX_USER_AGENT = 300;

    public ClientInfo {
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }
    }
}
