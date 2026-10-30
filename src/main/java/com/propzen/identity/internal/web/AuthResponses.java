package com.propzen.identity.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.internal.domain.AccountView;
import com.propzen.identity.internal.domain.IssuedTokens;
import jakarta.servlet.http.HttpServletRequest;
import com.propzen.identity.internal.domain.ClientInfo;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;

/**
 * Response bodies shared by sign-up, login, refresh and "who am I".
 */
final class AuthResponses {

    private AuthResponses() {
    }

    /**
     * Returned by sign-up verify, login and refresh. The UI keeps the access token in memory and sends it as
     * {@code Authorization: Bearer <accessToken>}; it keeps the refresh token to get a new pair when the
     * access token expires.
     */
    record AuthResponse(String tokenType, String accessToken, long accessTokenExpiresIn, String refreshToken,
                        long refreshTokenExpiresIn, AccountResponse account) {

        static AuthResponse from(IssuedTokens tokens, AccountView account) {
            return new AuthResponse("Bearer", tokens.accessToken(), tokens.accessTokenTtl().toSeconds(),
                    tokens.refreshToken(), tokens.refreshTokenTtl().toSeconds(), AccountResponse.from(account));
        }

        @Override
        public String toString() {
            return "AuthResponse[account=" + account + "]";
        }
    }

    /**
     * @param dealerStatus    dealers only: {@code pending_review}, {@code approved} or {@code rejected}
     * @param rejectionReason rejected dealers only
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AccountResponse(long accountId, String fullName, List<String> roles, String dealerStatus, String rejectionReason) {

        static AccountResponse from(AccountView view) {
            return new AccountResponse(view.accountId(), view.fullName(), view.roles(),
                    view.dealerStatus().map(status -> status.name().toLowerCase(Locale.ROOT)).orElse(null),
                    view.rejectionReason().orElse(null));
        }
    }

    static ClientInfo clientOf(HttpServletRequest request) {
        return new ClientInfo(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }
}
