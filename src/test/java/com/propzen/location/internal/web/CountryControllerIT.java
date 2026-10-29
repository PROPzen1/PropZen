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
}
