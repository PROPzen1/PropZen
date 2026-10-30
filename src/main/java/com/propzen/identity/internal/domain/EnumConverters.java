package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountStatus;

import com.propzen.identity.DealerStatus;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Converter;

final class EnumConverters {

    private EnumConverters() {
    }

    @Converter(autoApply = true)
    static class AccountStatusConverter extends LowercaseEnumConverter<AccountStatus> {
        AccountStatusConverter() {
            super(AccountStatus.class);
        }
    }

    @Converter(autoApply = true)
    static class DealerStatusConverter extends LowercaseEnumConverter<DealerStatus> {
        DealerStatusConverter() {
            super(DealerStatus.class);
        }
    }

    @Converter(autoApply = true)
    static class LoginMethodConverter extends LowercaseEnumConverter<LoginMethod> {
        LoginMethodConverter() {
            super(LoginMethod.class);
        }
    }

    @Converter(autoApply = true)
    static class RoleConverter extends LowercaseEnumConverter<Role> {
        RoleConverter() {
            super(Role.class);
        }
    }
}
