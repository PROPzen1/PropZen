package com.propzen.identity.internal.domain;

import com.propzen.shared.codes.ChallengePurpose;

/**
 * The Identity module's one-time code purposes. Keys: {@code identity:code:signup:…}, {@code identity:code:password-reset:…}.
 */
public final class IdentityCodePurposes {

    public static final ChallengePurpose SIGN_UP = new ChallengePurpose("identity", "signup");
    public static final ChallengePurpose PASSWORD_RESET = new ChallengePurpose("identity", "password-reset");

    private IdentityCodePurposes() {
    }
}
