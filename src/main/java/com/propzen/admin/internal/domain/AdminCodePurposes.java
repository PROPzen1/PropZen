package com.propzen.admin.internal.domain;

import com.propzen.shared.codes.ChallengePurpose;

/**
 * The Admin module's one-time code purposes. Keys: {@code admin:code:login:…}, {@code admin:code:password:…}.
 */
final class AdminCodePurposes {

    static final ChallengePurpose LOGIN = new ChallengePurpose("admin", "login");
    static final ChallengePurpose PASSWORD = new ChallengePurpose("admin", "password");

    private AdminCodePurposes() {
    }
}
