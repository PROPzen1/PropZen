package com.propzen.location.internal.domain;

import com.propzen.location.Countries;
import com.propzen.location.Country;
import com.propzen.location.internal.persistence.CountryRepository;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CountryCatalog implements Countries {

    private final CountryRepository countries;

    CountryCatalog(CountryRepository countries) {
        this.countries = countries;
    }

    @Override
    public List<Country> all() {
        return countries.findAllByOrderByNameAsc().stream().map(CountryEntity::toCountry).toList();
    }

    @Override
    public Optional<Country> findById(long id) {
        return countries.findById(id).map(CountryEntity::toCountry);
    }

    @Override
    public Optional<Country> findByIsoCode(String isoCode) {
        return isoCode == null ? Optional.empty() : countries.findByIsoCode(isoCode.strip().toUpperCase(Locale.ROOT)).map(CountryEntity::toCountry);
    }
}
