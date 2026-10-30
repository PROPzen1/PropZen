package com.propzen.location.internal.web;

import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.propzen.location.Countries;
import com.propzen.location.Country;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Country list for dropdowns: "which country do you live in?" for NRIs, and the country picker next to
 * a mobile number. The dialling code comes from libphonenumber, so there is no list to maintain.
 */
@RestController
@RequestMapping("/api/v1/countries")
class CountryController {

    private final Countries countries;
    private final PhoneNumberUtil phoneNumbers = PhoneNumberUtil.getInstance();

    CountryController(Countries countries) {
        this.countries = countries;
    }

    @GetMapping
    List<CountryResponse> list() {
        return countries.all().stream()
                .map(c -> new CountryResponse(c.id(), c.isoCode(), c.name(), dialingCode(c)))
                .toList();
    }

    // "+91" for India; null for the few places without their own phone numbers (such as Antarctica).
    private String dialingCode(Country country) {
        int code = phoneNumbers.getCountryCodeForRegion(country.isoCode());
        return code == 0 ? null : "+" + code;
    }

    /**
     * @param isoCode     send this back as {@code mobileCountryCode} on sign-up
     * @param dialingCode for display only, e.g. "India (+91)"
     */
    record CountryResponse(long id, String isoCode, String name, String dialingCode) {
    }
}
