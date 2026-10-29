package com.propzen.identity.internal.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.propzen.identity.internal.domain.Account;
import com.propzen.identity.internal.domain.AccountStatus;
import com.propzen.identity.internal.domain.CustomerProfile;
import com.propzen.identity.internal.domain.Role;
import com.propzen.identity.internal.domain.VerifiedContact;
import com.propzen.location.Countries;
import com.propzen.location.Country;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks the entities match the schema and that the database enforces the account rules.
 * Each test runs in a transaction that is rolled back, so nothing is left behind.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AccountPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CustomerProfileRepository profiles;

    @Autowired
    private Countries countries;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesACustomerWithProfileAndReadsItBack() {
        var account = accounts.saveAndFlush(newAccount("+919876543210", "asha@example.com", VerifiedContact.PHONE));
        var uae = country("AE");
        var profile = CustomerProfile.emptyFor(account);
        profile.changeResidenceCountry(uae.id());
        profiles.saveAndFlush(profile);
        entityManager.clear();

        var loaded = accounts.findByPhone("+919876543210").orElseThrow();
        assertThat(loaded.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(loaded.hasRole(Role.CUSTOMER)).isTrue();
        assertThat(loaded.phoneVerifiedAt()).contains(NOW);
        assertThat(loaded.emailVerifiedAt()).isEmpty();
        assertThat(profiles.findById(loaded.id()).orElseThrow().residenceCountryId()).contains(uae.id());
    }

    @Test
    void findsAndBlocksEmailsRegardlessOfCase() {
        accounts.saveAndFlush(newAccount("+919876543210", "Asha@Example.com", VerifiedContact.PHONE));

        assertThat(accounts.existsByEmail("asha@example.COM")).isTrue();
        assertThat(accounts.findByEmail("ASHA@example.com")).isPresent();
        assertThatThrownBy(() -> accounts.saveAndFlush(newAccount("+971501234567", "asha@example.com", VerifiedContact.EMAIL)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsADuplicatePhone() {
        accounts.saveAndFlush(newAccount("+919876543210", "one@example.com", VerifiedContact.PHONE));

        assertThatThrownBy(() -> accounts.saveAndFlush(newAccount("+919876543210", "two@example.com", VerifiedContact.PHONE)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsAPhoneNotInInternationalFormat() {
        assertThatThrownBy(() -> accounts.saveAndFlush(newAccount("09876543210", "asha@example.com", VerifiedContact.PHONE)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsAProfileForAnUnknownCountry() {
        var account = accounts.saveAndFlush(newAccount("+919876543210", "asha@example.com", VerifiedContact.PHONE));
        var profile = CustomerProfile.emptyFor(account);
        profile.changeResidenceCountry(-1L);

        assertThatThrownBy(() -> profiles.saveAndFlush(profile)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Account newAccount(String phone, String email, VerifiedContact verified) {
        return Account.signUp(phone, "Asha Rao", email, "not-a-real-hash", verified, NOW);
    }

    private Country country(String isoCode) {
        return countries.all().stream().filter(c -> c.isoCode().equals(isoCode)).findFirst().orElseThrow();
    }
}
