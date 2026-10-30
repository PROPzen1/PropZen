package com.propzen.search.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Customer search and listing pages, without logging in. Listings are written straight into the database here
 * (review and photos are tested elsewhere), all in Meerut, which no other test uses; before each test, Meerut's
 * live listings from earlier runs are taken down and the search cache is emptied.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicSearchIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    private Notifications notifications;

    private long meerut;
    private long localityA;
    private long localityB;
    private long dealerId;
    private String dealerToken;

    @BeforeEach
    void setUp() {
        meerut = jdbc.queryForObject("select id from cities where code = 'MRT'", Long.class);
        List<Long> localities = jdbc.queryForList("select id from localities where city_id = ? order by id limit 2", Long.class, meerut);
        localityA = localities.get(0);
        localityB = localities.get(1);
        jdbc.update("""
                update properties set status = 'sold', sold_at = now() where status = 'active'
                and locality_id in (select id from localities where city_id = ?)""", meerut);
        Set<String> keys = redis.keys("search:*");
        if (!keys.isEmpty()) {
            redis.delete(keys);
        }
        JsonNode dealer = signUpDealer();
        dealerId = dealer.get("account").get("accountId").asLong();
        dealerToken = dealer.get("accessToken").asString();
    }

    @Test
    void aLiveListingsPageShowsReadyPhotosAndOnlyTheDealersNameAndCompany() {
        long live = listing("rent", "apartment", 25_000, 2, 1100, "semi", 28.98, 77.70, localityA);
        photo(live, 0, "ready");
        photo(live, 1, "failed");
        photo(live, 2, "ready");

        var page = get("/api/v1/listings/" + live);

        assertThat(page).hasStatus(200);
        assertThat(page).bodyJson().extractingPath("$.photos.length()").isEqualTo(2);
        assertThat(page).bodyJson().extractingPath("$.photos[1].order").isEqualTo(2);
        assertThat(page).bodyJson().extractingPath("$.details.bhk").isEqualTo(2);
        assertThat(page).bodyJson().extractingPath("$.dealer.name").isEqualTo("Ravi Kumar");
        assertThat(page).bodyJson().extractingPath("$.dealer.companyName").isEqualTo("Kumar Realty");
        assertThat(page).bodyJson().doesNotHavePath("$.dealer.phone");
        assertThat(page).bodyJson().doesNotHavePath("$.dealer.email");
        assertThat(page).bodyJson().doesNotHavePath("$.dealer.reraNumber");
        assertThat(page).bodyJson().doesNotHavePath("$.status");
    }

    @Test
    void anythingNotLiveIsNotFound() {
        long waiting = listing("rent", "apartment", 25_000, 2, 1100, null, 28.98, 77.70, localityA);
        jdbc.update("update properties set status = 'pending_review', published_at = null where id = ?", waiting);
        long sold = listing("rent", "apartment", 25_000, 2, 1100, null, 28.98, 77.70, localityA);
        jdbc.update("update properties set status = 'sold', sold_at = now() where id = ?", sold);

        for (long id : List.of(waiting, sold, 999_999_999L)) {
            var page = get("/api/v1/listings/" + id);
            assertThat(page).hasStatus(404);
            assertThat(page).bodyJson().extractingPath("$.code").isEqualTo("listing_not_found");
        }
    }

    @Test
    void aCachedListingDisappearsAsSoonAsItsPausedAndComesBackWhenResumed() {
        long live = listing("sale", "plot", 4_500_000, null, 1800, null, 28.98, 77.70, localityA);
        assertThat(get("/api/v1/listings/" + live)).hasStatus(200);
        assertThat(redis.hasKey("search:listing:" + live)).as("cached").isTrue();

        assertThat(dealerPost("/api/v1/dealer/listings/" + live + "/pause")).hasStatus(200);
        assertThat(get("/api/v1/listings/" + live)).hasStatus(404);

        assertThat(dealerPost("/api/v1/dealer/listings/" + live + "/resume")).hasStatus(200);
        assertThat(get("/api/v1/listings/" + live)).hasStatus(200);
    }

    @Test
    void filtersNarrowTheResults() {
        listing("rent", "apartment", 18_000, 1, 600, "unfurnished", 28.98, 77.70, localityA);
        listing("rent", "apartment", 25_000, 2, 1100, "semi", 28.98, 77.70, localityA);
        listing("rent", "builder_floor", 32_000, 3, 1500, "fully", 28.98, 77.70, localityB);
        listing("rent", "independent_house", 60_000, 6, 4000, "semi", 28.98, 77.70, localityB);
        listing("rent", "commercial_shop", 40_000, null, 500, null, 28.98, 77.70, localityA);
        listing("sale", "apartment", 5_500_000, 2, 1100, "semi", 28.98, 77.70, localityA);

        assertThat(total("{}")).as("all rentals in Meerut").isEqualTo(5);
        assertThat(total("""
                {"localityIds": [%d]}""".formatted(localityB))).isEqualTo(2);
        assertThat(total("""
                {"propertyTypes": ["apartment", "builder_floor"]}""")).isEqualTo(3);
        assertThat(total("""
                {"priceMin": 20000, "priceMax": 40000}""")).isEqualTo(3);
        assertThat(total("""
                {"bhk": [2, 5]}""")).as("2 BHK, and 5 or more").isEqualTo(2);
        assertThat(total("""
                {"areaMin": 1000, "areaMax": 2000}""")).isEqualTo(2);
        assertThat(total("""
                {"furnishing": "semi"}""")).isEqualTo(2);
        assertThat(total("""
                {"localityIds": [999999999]}""")).as("localities of another city are ignored").isZero();

        var cards = search("""
                {"cityId": %d, "purpose": "sale"}""".formatted(meerut)).get("items");
        assertThat(cards).hasSize(1);
        JsonNode card = cards.get(0);
        assertThat(card.get("dealerCompany").asString()).isEqualTo("Kumar Realty");
        assertThat(card.get("city").get("name").asString()).isEqualTo("Meerut");
        assertThat(card.has("description")).as("cards stay light").isFalse();
    }

    @Test
    void loadMorePagesThroughEveryResultOnceInOrder() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(listing("rent", "apartment", 20_000 + i * 1000, 2, 1000, null, 28.98, 77.70, localityA));
            jdbc.update("update properties set published_at = now() - make_interval(hours => ?) where id = ?", 10 - i, ids.getLast());
        }

        List<Long> seen = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            JsonNode page = search("""
                    {"cityId": %d, "purpose": "rent", "size": 2%s}""".formatted(meerut, cursor == null ? "" : ", \"cursor\": \"" + cursor + "\""));
            page.get("items").forEach(item -> seen.add(item.get("id").asLong()));
            assertThat(page.get("total").asLong()).isEqualTo(5);
            cursor = page.get("next").isNull() ? null : page.get("next").asString();
            pages++;
        } while (cursor != null);

        assertThat(pages).isEqualTo(3);
        assertThat(seen).as("newest first, each once").containsExactly(ids.get(4), ids.get(3), ids.get(2), ids.get(1), ids.get(0));

        JsonNode cheapest = search("""
                {"cityId": %d, "purpose": "rent", "sort": "priceLow", "size": 2}""".formatted(meerut));
        assertThat(cheapest.get("items").get(0).get("price").asLong()).isEqualTo(20_000);
        JsonNode next = search("""
                {"cityId": %d, "purpose": "rent", "sort": "priceLow", "size": 2, "cursor": "%s"}""".formatted(meerut, cheapest.get("next").asString()));
        assertThat(next.get("items").get(0).get("price").asLong()).isEqualTo(22_000);

        var otherSearch = post("/api/v1/listings/search", """
                {"cityId": %d, "purpose": "rent", "sort": "priceHigh", "cursor": "%s"}""".formatted(meerut, cheapest.get("next").asString()));
        assertThat(otherSearch).hasStatus(400);
        assertThat(otherSearch).bodyJson().extractingPath("$.errors.cursor").asString().contains("Please search again");
        assertThat(post("/api/v1/listings/search", """
                {"cityId": %d, "purpose": "rent", "cursor": "not-a-cursor"}""".formatted(meerut))).hasStatus(400);
    }

    @Test
    void deepScrollingStopsAtAThousandResults() {
        long first = listing("rent", "apartment", 20_000, 2, 1000, null, 28.98, 77.70, localityA);
        jdbc.update("""
                insert into properties (posted_by, locality_id, purpose, property_type, title, description, price, area_sqft, bhk,
                                        latitude, longitude, details, status, submitted_at, published_at)
                select posted_by, locality_id, purpose, property_type, title, description, price + n, area_sqft, bhk, latitude, longitude,
                       details, status, submitted_at, published_at - make_interval(secs => n)
                from properties, generate_series(1, 1010) n where id = ?""", first);

        String cursor = null;
        int seen = 0;
        JsonNode page;
        do {
            page = search("""
                    {"cityId": %d, "purpose": "rent", "size": 50%s}""".formatted(meerut, cursor == null ? "" : ", \"cursor\": \"" + cursor + "\""));
            seen += page.get("items").size();
            cursor = page.get("next").isNull() ? null : page.get("next").asString();
        } while (cursor != null);

        assertThat(seen).isEqualTo(1000);
        assertThat(page.get("limitReached").asBoolean()).isTrue();
        assertThat(page.get("total").asLong()).isEqualTo(1011);
    }

    @Test
    void mapAreaAndNearMe() {
        // Points about 1 km, 5 km and 30 km north of the centre.
        long near = listing("rent", "apartment", 20_000, 2, 1000, null, 28.9900, 77.7000, localityA);
        long fiveKm = listing("rent", "apartment", 21_000, 2, 1000, null, 29.0260, 77.7000, localityA);
        long far = listing("rent", "apartment", 22_000, 2, 1000, null, 29.2500, 77.7000, localityA);

        JsonNode inArea = search("""
                {"cityId": %d, "purpose": "rent", "bounds": {"north": 29.05, "south": 28.95, "east": 77.75, "west": 77.65}}""".formatted(meerut));
        assertThat(ids(inArea)).containsExactlyInAnyOrder(near, fiveKm);

        JsonNode nearest = search("""
                {"cityId": %d, "purpose": "rent", "near": {"latitude": 28.9810, "longitude": 77.7000, "radiusKm": 10}, "sort": "nearest"}"""
                .formatted(meerut));
        assertThat(ids(nearest)).containsExactly(near, fiveKm);
        assertThat(nearest.get("items").get(0).get("distanceKm").asDouble()).isEqualTo(1.0);
        assertThat(nearest.get("items").get(1).get("distanceKm").asDouble()).isEqualTo(5.0);
        assertThat(ids(search("""
                {"cityId": %d, "purpose": "rent"}""".formatted(meerut)))).contains(far);
    }

    @Test
    void repeatedSearchesComeFromTheCache() {
        listing("rent", "apartment", 20_000, 2, 1000, null, 28.98, 77.70, localityA);
        assertThat(total("{}")).isEqualTo(1);

        listing("rent", "apartment", 21_000, 2, 1000, null, 28.98, 77.70, localityA);

        assertThat(total("{}")).as("same search within a minute: the cached answer").isEqualTo(1);
        assertThat(total("""
                {"size": 19}""")).as("a different search: fresh results, total cached for a few minutes").isEqualTo(1);
        assertThat(total("""
                {"priceMin": 0}""")).as("different filters: counted afresh").isEqualTo(2);
    }

    @Test
    void checksTheSearch() {
        var missing = post("/api/v1/listings/search", "{}");
        assertThat(missing).hasStatus(400);
        assertThat(missing).bodyJson().extractingPath("$.errors.cityId").isEqualTo("Choose a city.");
        assertThat(missing).bodyJson().extractingPath("$.errors.purpose").isEqualTo("Choose rent or buy.");

        var wrong = post("/api/v1/listings/search", """
                {"cityId": %d, "purpose": "rent", "priceMin": 50000, "priceMax": 10000, "sort": "nearest"}""".formatted(meerut));
        assertThat(wrong).bodyJson().extractingPath("$.errors.priceMax").isEqualTo("The highest price can't be below the lowest.");
        assertThat(wrong).bodyJson().extractingPath("$.errors.sort").isEqualTo("Sorting by nearest needs a \"near\" location.");
        assertThat(post("/api/v1/listings/search", """
                {"cityId": %d, "purpose": "rent", "near": {"latitude": 28.98, "longitude": 77.70, "radiusKm": 50}}""".formatted(meerut)))
                .bodyJson().extractingPath("$.errors['near.radiusKm']").isEqualTo("The radius must be 0.1 to 25 km.");
    }

    // --- helpers ---

    private long listing(String purpose, String type, long price, Integer bhk, int area, String furnishing, double latitude,
                         double longitude, long locality) {
        String details = furnishing == null ? "{}" : "{\"furnishing\": \"" + furnishing + "\"}";
        return jdbc.queryForObject("""
                insert into properties (posted_by, locality_id, purpose, property_type, title, description, price, area_sqft, bhk,
                                        latitude, longitude, details, status, submitted_at, published_at)
                values (?, ?, ?, ?, 'A listing in Meerut for search tests', 'A description long enough for the database check.',
                        ?, ?, ?, ?, ?, ?::jsonb, 'active', now(), now())
                returning id""", Long.class, dealerId, locality, purpose, type, price, area, bhk, latitude, longitude, details);
    }

    private void photo(long listingId, int order, String status) {
        String key = "dealers/%d/photos/test-%d-%d".formatted(dealerId, listingId, order);
        jdbc.update("""
                insert into property_photos (property_id, dealer_id, upload_key, photo_key, sort_order, status, size_bytes, width, height,
                                             failure_reason, processed_at)
                values (?, ?, ?, ?, ?, ?, 1000, ?, ?, ?, now())""", listingId, dealerId, "uploads/" + key + ".jpg", key, order, status,
                "ready".equals(status) ? 1600 : null, "ready".equals(status) ? 1200 : null,
                "failed".equals(status) ? "This file isn't a JPEG photo." : null);
    }

    private long total(String extraFilters) {
        String filters = extraFilters.strip();
        String body = "{\"cityId\": %d, \"purpose\": \"rent\"%s".formatted(meerut, filters.equals("{}") ? "}" : ", " + filters.substring(1));
        return search(body).get("total").asLong();
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asLong()));
        assertThat(new HashSet<>(ids)).hasSameSizeAs(ids);
        return ids;
    }

    private JsonNode search(String body) {
        var result = post("/api/v1/listings/search", body);
        assertThat(result).hasStatus(200);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).exchange();
    }

    private MvcTestResult dealerPost(String uri) {
        return mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + dealerToken).exchange();
    }

    private JsonNode signUpDealer() {
        String mobile = "94" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "search" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        var started = mvc.post().uri("/api/v1/auth/signup/dealer").contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName": "Ravi Kumar", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN", "password": "a long enough password",
                 "acceptedPolicyIds": %s, "companyName": "Kumar Realty", "reraNumber": "A51900012345"}"""
                .formatted(email, mobile, consents.currentPolicies().stream().map(Policy::id).toList())).exchange();
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON).content("""
                {"signupId": "%s", "code": "%s"}""".formatted(json.readTree(started.getResponse().getContentAsByteArray())
                .get("signupId").asString(), code.getValue())).exchange();
        assertThat(verified).hasStatus(200);
        return json.readTree(verified.getResponse().getContentAsByteArray());
    }
}
