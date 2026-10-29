package com.propzen.identity.internal.domain;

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
    static class RoleConverter extends LowercaseEnumConverter<Role> {
        RoleConverter() {
            super(Role.class);
        }
    }
}
