package com.propzen.identity.internal.domain;

import com.propzen.identity.ContactRoutes;
import com.propzen.identity.internal.persistence.AccountRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountContactRoutes implements ContactRoutes {

    private final AccountRepository accounts;
    private final AccountContacts contacts;

    AccountContactRoutes(AccountRepository accounts, AccountContacts contacts) {
        this.accounts = accounts;
        this.contacts = contacts;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContactRoute> forAccount(long accountId) {
        return accounts.findById(accountId).map(contacts::routeFor).map(route -> new ContactRoute(route.channel(), route.to()));
    }
}
