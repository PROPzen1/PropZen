package com.propzen.location.internal.web;

import com.propzen.location.Countries;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Country list for dropdowns, such as "which country do you live in?" for NRIs.
 */
@RestController
@RequestMapping("/api/v1/countries")
class CountryController {

    private final Countries countries;

    CountryController(Countries countries) {
        this.countries = countries;
    }

    @GetMapping
    List<CountryResponse> list() {
        return countries.all().stream()
                .map(c -> new CountryResponse(c.id(), c.isoCode(), c.name()))
                .toList();
    }

    record CountryResponse(long id, String isoCode, String name) {
    }
}
