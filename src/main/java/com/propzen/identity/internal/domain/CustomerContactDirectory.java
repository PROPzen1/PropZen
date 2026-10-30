package com.propzen.identity.internal.domain;

import com.propzen.identity.CustomerContacts;
import com.propzen.identity.internal.persistence.AccountRepository;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CustomerContactDirectory implements CustomerContacts {

    private final AccountRepository accounts;

    CustomerContactDirectory(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, CustomerContact> find(Collection<Long> accountIds) {
        if (accountIds.isEmpty()) {
            return Map.of();
        }
        return accounts.findAllById(accountIds).stream().collect(Collectors.toMap(Account::id,
                account -> new CustomerContact(account.fullName(), account.phone(), account.email())));
    }
}
