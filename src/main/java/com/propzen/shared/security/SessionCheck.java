package com.propzen.shared.security;

/**
 * Answers "is this session still active?" for every authenticated request, so a logged-out or revoked
 * session stops working at once rather than when its access token expires. Implemented by the Identity module.
 */
public interface SessionCheck {

    boolean isActive(long sessionId);
}
