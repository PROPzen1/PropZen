package com.propzen.location.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.propzen.location.City;
import com.propzen.location.Places;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Places data and typo-tolerant locality suggestions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlacesIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Places places;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void hasEveryStateAndUnionTerritory() {
        assertThat(jdbc.queryForObject("select count(*) from states where type = 'state'", Integer.class)).isEqualTo(28);
        assertThat(jdbc.queryForObject("select count(*) from states where type = 'union_territory'", Integer.class)).isEqualTo(8);
    }

    @Test
    void listsTheDelhiNcrCitiesWithTheirStates() {
        var response = mvc.get().uri("/api/v1/cities").exchange();

        assertThat(response).hasStatus(200);
        List<String> names = new ArrayList<>();
        read(response).forEach(city -> names.add(city.get("name").asString()));
        assertThat(names).containsExactly("Delhi", "Faridabad", "Ghaziabad", "Greater Noida", "Gurugram", "Meerut", "Noida");
        assertThat(response).bodyJson().extractingPath("$[?(@.code == 'GGN')].stateName").asArray().containsExactly("Haryana");
        assertThat(response).bodyJson().extractingPath("$[?(@.code == 'DEL')].stateName").asArray().containsExactly("Delhi");
    }

    @Test
    void suggestsLocalitiesAsTheUserTypes() {
        // An exact name match comes first, then names that start with the text.
        assertThat(suggestionNames("GGN", "sohna")).startsWith("Sohna", "Sohna Road");
        assertThat(suggestionNames("GZB", "indira")).containsExactly("Indirapuram");
        // The closest whole name first.
        assertThat(suggestionNames("GGN", "golf course")).containsExactly("Golf Course Road", "Golf Course Extension Road");
    }

    @Test
    void sharingAWordIsntEnoughForATypoMatch() {
        assertThat(suggestionNames("GGN", "sohana road")).containsExactly("Sohna Road");
        assertThat(suggestionNames("DEL", "gk 2")).doesNotContain("Mayur Vihar Phase 2");
    }

    @Test
    void toleratesTypos() {
        assertThat(suggestionNames("GGN", "sohana road")).first().isEqualTo("Sohna Road");
        assertThat(suggestionNames("GZB", "indrapuram")).contains("Indirapuram");
    }

    @Test
    void findsLocalitiesByTheirOtherSpellings() {
        assertThat(suggestionNames("GNO", "noida extension")).first().isEqualTo("Greater Noida West");
        assertThat(suggestionNames("DEL", "gk 2")).contains("Greater Kailash 2");
        assertThat(suggestionNames("GGN", "northern peripheral")).first().isEqualTo("Dwarka Expressway");
    }

    @Test
    void onlySuggestsLocalitiesInTheChosenCity() {
        assertThat(suggestionNames("GGN", "indirapuram")).isEmpty();
    }

    @Test
    void rejectsAnUnknownCityOrTooLittleText() {
        assertThat(mvc.get().uri("/api/v1/localities/suggest?cityId=999999&q=sohna").exchange())
                .bodyJson().extractingPath("$.errors.cityId").isEqualTo("Choose a city from the list.");
        assertThat(mvc.get().uri("/api/v1/localities/suggest?cityId=" + cityId("GGN") + "&q=s").exchange())
                .bodyJson().extractingPath("$.errors.q").isEqualTo("Type 2 to 50 characters.");
    }

    @Test
    void treatsTypedWildcardsAsPlainText() {
        assertThat(suggestionNames("GGN", "%%")).isEmpty();
    }

    @Test
    void localitiesAreUniquePerCity() {
        assertThat(jdbc.queryForObject("""
                select count(*) from (select city_id, lower(name) from localities group by 1, 2 having count(*) > 1) d""",
                Integer.class)).isZero();
    }

    private List<String> suggestionNames(String cityCode, String text) {
        var response = mvc.get().uri("/api/v1/localities/suggest?cityId={id}&q={q}", cityId(cityCode), text).exchange();
        assertThat(response).hasStatus(200);
        List<String> names = new ArrayList<>();
        read(response).forEach(locality -> names.add(locality.get("name").asString()));
        assertThat(names).hasSizeLessThanOrEqualTo(10);
        return names;
    }

    private long cityId(String code) {
        return places.activeCities().stream().filter(city -> city.code().equals(code)).map(City::id).findFirst().orElseThrow();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
