package com.propzen.location.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CountryControllerIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void listsEveryIsoCountrySortedByName() {
        var response = assertThat(mvc.get().uri("/api/v1/countries")).hasStatusOk().bodyJson();

        response.extractingPath("$.length()").isEqualTo(249);
        response.extractingPath("$[0].name").isEqualTo("Afghanistan");
        response.extractingPath("$[?(@.isoCode == 'IN')].name").asArray().containsExactly("India");
    }

    @Test
    void includesEachCountrysDiallingCode() {
        var response = assertThat(mvc.get().uri("/api/v1/countries")).hasStatusOk().bodyJson();

        response.extractingPath("$[?(@.isoCode == 'IN')].dialingCode").asArray().containsExactly("+91");
        response.extractingPath("$[?(@.isoCode == 'AE')].dialingCode").asArray().containsExactly("+971");
        // The US and Canada share +1; they're told apart by isoCode, which is what sign-up uses.
        response.extractingPath("$[?(@.isoCode == 'US')].dialingCode").asArray().containsExactly("+1");
        response.extractingPath("$[?(@.isoCode == 'CA')].dialingCode").asArray().containsExactly("+1");
        response.extractingPath("$[?(@.isoCode == 'AQ')].dialingCode").asArray().containsExactly((Object) null);
    }
}
