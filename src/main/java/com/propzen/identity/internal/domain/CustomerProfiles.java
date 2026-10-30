package com.propzen.identity.internal.domain;

import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.CustomerProfileRepository;
import com.propzen.location.City;
import com.propzen.location.Countries;
import com.propzen.location.Country;
import com.propzen.location.Places;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer viewing and editing their own profile. Email and phone never change.
 */
@Service
public class CustomerProfiles {

    private final AccountRepository accounts;
    private final CustomerProfileRepository profiles;
    private final Countries countries;
    private final Places places;

    public CustomerProfiles(AccountRepository accounts, CustomerProfileRepository profiles, Countries countries, Places places) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.countries = countries;
        this.places = places;
    }

    @Transactional(readOnly = true)
    public View view(long accountId) {
        Account account = accounts.findById(accountId).filter(a -> a.hasRole(Role.CUSTOMER))
                .orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("customer"));
        CustomerProfile profile = profiles.findById(accountId).orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("customer"));
        Country residence = profile.residenceCountryId().flatMap(countries::findById).orElse(null);
        City preferredCity = profile.preferredCityId().flatMap(places::findActiveCity).orElse(null);
        return new View(account.id(), account.fullName(), account.email(), account.emailVerifiedAt().isPresent(),
                account.phone(), account.phoneVerifiedAt().isPresent(), residence, preferredCity, profile.budgetMin().orElse(null),
                profile.budgetMax().orElse(null), account.createdAt(), account.lastLoginAt().orElse(null));
    }

    /**
     * Saves the editable fields: the whole form, as sent.
     *
     * @param residenceCountry ISO code such as {@code AE}; null clears it
     * @param preferredCityId  an active city's id; null clears it
     * @param budgetMin        whole rupees; null for no minimum
     * @param budgetMax        whole rupees; null for no maximum
     */
    @Transactional
    public View update(long accountId, String fullName, String residenceCountry, Long preferredCityId, Long budgetMin, Long budgetMax) {
        if (budgetMin != null && budgetMax != null && budgetMin > budgetMax) {
            throw new ProfileUpdateException.InvalidField("budgetMax", "The maximum budget must be at least the minimum.");
        }
        Long countryId = residenceCountry == null ? null : countries.findByIsoCode(residenceCountry).map(Country::id)
                .orElseThrow(() -> new ProfileUpdateException.InvalidField("residenceCountry", "Choose a country from the list."));
        if (preferredCityId != null && places.findActiveCity(preferredCityId).isEmpty()) {
            throw new ProfileUpdateException.InvalidField("preferredCityId", "Choose a city from the list.");
        }

        Account account = accounts.findById(accountId).filter(a -> a.hasRole(Role.CUSTOMER))
                .orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("customer"));
        CustomerProfile profile = profiles.findById(accountId).orElseThrow(() -> new ProfileUpdateException.NoSuchProfile("customer"));
        account.rename(Names.tidy(fullName));
        profile.changeResidenceCountry(countryId);
        profile.changePreferredCity(preferredCityId);
        profile.changeBudget(budgetMin, budgetMax);
        profiles.flush();
        return view(accountId);
    }

    /**
     * @param residenceCountry null if not given
     * @param preferredCity    null if not given (or no longer offered)
     */
    public record View(long accountId, String fullName, String email, boolean emailVerified, String phone,
                       boolean phoneVerified, Country residenceCountry, City preferredCity, Long budgetMin, Long budgetMax,
                       Instant signedUpAt, Instant lastLoginAt) {
    }
}
