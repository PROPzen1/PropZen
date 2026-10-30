package com.propzen.listings.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.identity.DealerReviews;
import com.propzen.notifications.Channel;
import com.propzen.notifications.CodePurpose;
import com.propzen.notifications.Notifications;
import com.propzen.testsupport.TestPhotos;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
 * Dealers posting and managing their own listings.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DealerListingsIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private Consents consents;

    @Autowired
    private DealerReviews reviews;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private Notifications notifications;

    @Test
    void anApprovedDealerPostsARentalApartment() {
        String dealer = approvedDealer();

        var posted = post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer);

        assertThat(posted).hasStatus(200);
        assertThat(posted).bodyJson().extractingPath("$.status").isEqualTo("pending_review");
        assertThat(posted).bodyJson().extractingPath("$.locality.name").isEqualTo("Golf Course Road");
        assertThat(posted).bodyJson().extractingPath("$.city.name").isEqualTo("Gurugram");
        assertThat(posted).bodyJson().extractingPath("$.title").isEqualTo("Semi-furnished 3 BHK near Golf Course Road");
        assertThat(posted).bodyJson().extractingPath("$.latitude").isEqualTo(28.4421);
        assertThat(posted).bodyJson().extractingPath("$.details.bhk").isEqualTo(3);
        assertThat(posted).bodyJson().extractingPath("$.details.securityDeposit").isEqualTo(150000);
        assertThat(posted).bodyJson().extractingPath("$.photos.length()").isEqualTo(4);
        assertThat(posted).bodyJson().extractingPath("$.photos[0].status").isEqualTo("processing");
        assertThat(posted).bodyJson().extractingPath("$.coverPhoto.order").isEqualTo(0);
        long id = read(posted).get("id").asLong();
        assertThat(jdbc.queryForObject("select bhk from properties where id = ?", Integer.class, id)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select (details -> 'bhk') is not null from properties where id = ?", Boolean.class, id))
                .as("bhk lives in its own column, not twice").isFalse();

        var usage = get("/api/v1/dealer/listings/usage", dealer);
        assertThat(usage).bodyJson().extractingPath("$.inUse").isEqualTo(1);
        assertThat(usage).bodyJson().extractingPath("$.limit").isEqualTo(10);
    }

    @Test
    void aPlotNeedsItsSizeAndHasNoBedrooms() {
        String dealer = approvedDealer();

        var plot = post("/api/v1/dealer/listings", """
                {"purpose": "sale", "propertyType": "plot", "title": "Corner plot on Sohna Road",
                 "description": "East facing corner plot in a gated society, close to the main road.",
                 "localityId": %d, "price": 12500000, "areaSqft": 2700, "latitude": 28.3900, "longitude": 77.0500,
                 "details": {"plotLengthFt": 60, "plotWidthFt": 45, "cornerPlot": true},
                 "photos": %s}""".formatted(locality("Sohna Road"), photos(dealer)), dealer);
        assertThat(plot).hasStatus(200);
        assertThat(plot).bodyJson().doesNotHavePath("$.details.bhk");

        var wrong = post("/api/v1/dealer/listings", """
                {"purpose": "sale", "propertyType": "plot", "title": "Corner plot on Sohna Road",
                 "description": "East facing corner plot in a gated society, close to the main road.",
                 "localityId": %d, "price": 12500000, "areaSqft": 2700, "latitude": 28.3900, "longitude": 77.0500,
                 "details": {"bhk": 2}, "photos": %s}""".formatted(locality("Sohna Road"), photos(dealer)), dealer);
        assertThat(wrong).hasStatus(400);
        assertThat(wrong).bodyJson().extractingPath("$.errors['details.bhk']").isEqualTo("Not a field for this type of property.");
        assertThat(wrong).bodyJson().extractingPath("$.errors['details.plotLengthFt']").isEqualTo("This is required for this type of property.");
    }

    @Test
    void reportsEveryProblemAtOnce() {
        String dealer = approvedDealer();

        var result = post("/api/v1/dealer/listings", """
                {"purpose": "sale", "propertyType": "apartment", "title": "3 BHK flat for sale here",
                 "description": "Spacious flat with good ventilation and a clubhouse in the society.",
                 "localityId": 999999, "price": 8500000, "areaSqft": 1650, "latitude": 77.0436, "longitude": 28.4211,
                 "details": {"bathrooms": 2, "furnishing": "luxury", "floor": 20, "totalFloors": 12, "pool": true,
                             "securityDeposit": 100000},
                 "photos": [{"uploadKey": "uploads/1/not-mine.jpg"}]}""", dealer);

        assertThat(result).hasStatus(400);
        var errors = read(result).get("errors");
        assertThat(errors.get("localityId").asString()).isEqualTo("Choose a locality from the suggestions.");
        assertThat(errors.get("latitude").asString()).contains("swapped");
        assertThat(errors.get("details.bhk").asString()).isEqualTo("This is required for this type of property.");
        assertThat(errors.get("details.furnishing").asString()).isEqualTo("Must be one of: fully, semi, unfurnished.");
        assertThat(errors.get("details.floor").asString()).isEqualTo("The floor can't be above the total number of floors.");
        assertThat(errors.get("details.pool").asString()).isEqualTo("Not a field for this type of property.");
        assertThat(errors.get("details.securityDeposit").asString())
                .as("deposit is a rental field").isEqualTo("Not a field for this type of property.");
        assertThat(errors.get("photos").asString()).isEqualTo("Add 4 to 15 photos.");
        assertThat(errors.get("photos[0]").asString()).isEqualTo("This isn't one of your uploads. Please add the photo again.");
    }

    @Test
    void checksTheBasicFieldsToo() {
        var result = post("/api/v1/dealer/listings", """
                {"purpose": "lease", "propertyType": "castle", "title": "short", "description": "too short",
                 "price": 0, "areaSqft": 0}""", approvedDealer());

        assertThat(result).hasStatus(400);
        var errors = read(result).get("errors");
        assertThat(errors.get("purpose").asString()).isEqualTo("Choose sale or rent.");
        assertThat(errors.get("propertyType").asString()).isEqualTo("Choose the type of property.");
        assertThat(errors.get("title").asString()).isEqualTo("The title must be 10 to 120 characters.");
        assertThat(errors.get("localityId").asString()).isEqualTo("Choose a locality from the suggestions.");
        assertThat(errors.get("latitude").asString()).isEqualTo("Place the pin on the map.");
        assertThat(errors.get("price").asString()).isEqualTo("The price must be more than zero.");
        assertThat(errors.get("photos").asString()).isEqualTo("Add photos to the listing.");
    }

    @Test
    void onlyApprovedDealersCanPost() {
        // An approved dealer's form; the pending dealer can't get upload links of their own.
        String form = apartmentForRent(approvedDealer());
        var pending = post("/api/v1/dealer/listings", form, signUp(true).get("accessToken").asString());
        assertThat(pending).hasStatus(403);
        assertThat(pending).bodyJson().extractingPath("$.code").isEqualTo("dealer_not_approved");

        var customer = post("/api/v1/dealer/listings", form, signUp(false).get("accessToken").asString());
        assertThat(customer).hasStatus(403);
    }

    @Test
    void aDealerCanHaveTenListingsInUseAtOnce() {
        String dealer = approvedDealer();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ids.add(read(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).get("id").asLong());
        }

        var eleventh = post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer);
        assertThat(eleventh).hasStatus(409);
        assertThat(eleventh).bodyJson().extractingPath("$.code").isEqualTo("listing_limit_reached");
        assertThat(eleventh).bodyJson().extractingPath("$.limit").isEqualTo(10);

        // Selling one frees its slot; rejected ones don't use a slot either.
        jdbc.update("update properties set status = 'sold', published_at = now(), sold_at = now() where id = ?", ids.get(0));
        jdbc.update("update properties set status = 'rejected', reviewed_at = now(), rejection_reason = 'Test rejection reason' where id = ?", ids.get(1));
        assertThat(get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(8);
        assertThat(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).hasStatus(200);
    }

    @Test
    void twoSubmitsAtTheSameMomentCantBothTakeTheLastSlot() throws Exception {
        String dealer = approvedDealer();
        for (int i = 0; i < 9; i++) {
            post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer);
        }

        String firstForm = apartmentForRent(dealer);
        String secondForm = apartmentForRent(dealer);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = pool.submit(submitAfter(start, firstForm, dealer));
            Future<Integer> second = pool.submit(submitAfter(start, secondForm, dealer));
            start.countDown();
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdown();
        }
        assertThat(get("/api/v1/dealer/listings/usage", dealer)).bodyJson().extractingPath("$.inUse").isEqualTo(10);
    }

    @Test
    void aListingWaitingForReviewCanBeEditedButNotLater() {
        String dealer = approvedDealer();
        long id = read(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).get("id").asLong();

        var edited = put("/api/v1/dealer/listings/" + id, apartmentForRent(dealer).replace("\"price\": 75000", "\"price\": 72000"), dealer);
        assertThat(edited).hasStatus(200);
        assertThat(edited).bodyJson().extractingPath("$.price").isEqualTo(72000);

        jdbc.update("update properties set status = 'active', published_at = now() where id = ?", id);
        var tooLate = put("/api/v1/dealer/listings/" + id, apartmentForRent(dealer), dealer);
        assertThat(tooLate).hasStatus(409);
        assertThat(tooLate).bodyJson().extractingPath("$.code").isEqualTo("listing_not_editable");
    }

    @Test
    void anotherDealersListingLooksLikeItDoesntExist() {
        String dealer = approvedDealer();
        long id = read(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).get("id").asLong();
        String someoneElse = approvedDealer();

        var view = get("/api/v1/dealer/listings/" + id, someoneElse);
        assertThat(view).hasStatus(404);
        assertThat(view).bodyJson().extractingPath("$.code").isEqualTo("listing_not_found");
        assertThat(put("/api/v1/dealer/listings/" + id, apartmentForRent(someoneElse), someoneElse)).hasStatus(404);
    }

    @Test
    void searchesMyListingsWithFiltersSortingAndPages() {
        String dealer = approvedDealer();
        post("/api/v1/dealer/listings", apartmentForRent(dealer).replace("\"price\": 75000", "\"price\": 60000"), dealer);
        post("/api/v1/dealer/listings", apartmentForRent(dealer).replace("\"price\": 75000", "\"price\": 90000"), dealer);
        long sold = read(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).get("id").asLong();
        jdbc.update("update properties set status = 'sold', published_at = now(), sold_at = now() where id = ?", sold);

        var all = read(post("/api/v1/dealer/listings/search", "{}", dealer));
        assertThat(all.get("totalItems").asLong()).isEqualTo(3);

        var waiting = read(post("/api/v1/dealer/listings/search", """
                {"status": ["pending_review"], "sort": "priceHigh", "size": 1}""", dealer));
        assertThat(waiting.get("totalItems").asLong()).isEqualTo(2);
        assertThat(waiting.get("totalPages").asInt()).isEqualTo(2);
        assertThat(waiting.get("items").get(0).get("price").asLong()).isEqualTo(90000);

        assertThat(read(post("/api/v1/dealer/listings/search", """
                {"purpose": "sale"}""", dealer)).get("totalItems").asLong()).isZero();
        assertThat(post("/api/v1/dealer/listings/search", """
                {"sort": "cheapest"}""", dealer)).bodyJson().extractingPath("$.errors.sort")
                .isEqualTo("Sort must be newest, oldest, priceLow or priceHigh.");
    }

    @Test
    void retiredLocalitiesCantBeChosenButOldListingsKeepThem() {
        String dealer = approvedDealer();
        long id = read(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer)).get("id").asLong();
        long golfCourseRoad = locality("Golf Course Road");
        jdbc.update("update localities set status = 'inactive' where id = ?", golfCourseRoad);
        try {
            assertThat(post("/api/v1/dealer/listings", apartmentForRent(dealer), dealer))
                    .bodyJson().extractingPath("$.errors.localityId").isEqualTo("Choose a locality from the suggestions.");
            assertThat(get("/api/v1/dealer/listings/" + id, dealer)).bodyJson().extractingPath("$.locality.name").isEqualTo("Golf Course Road");
        } finally {
            jdbc.update("update localities set status = 'active' where id = ?", golfCourseRoad);
        }
    }

    // --- helpers ---

    private Callable<Integer> submitAfter(CountDownLatch start, String form, String dealer) {
        return () -> {
            start.await();
            return post("/api/v1/dealer/listings", form, dealer).getResponse().getStatus();
        };
    }

    /** A valid rental form with 4 freshly uploaded photos of {@code dealer}'s. */
    private String apartmentForRent(String dealer) {
        String photos = TestPhotos.photosJson(TestPhotos.uploadSome(mvc, json, dealer, 4));
        return """
                {"purpose": "rent", "propertyType": "apartment", "title": "Semi-furnished 3 BHK near Golf Course Road",
                 "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
                 "localityId": %d, "addressLine": "Tower B,   DLF Park Place", "price": 75000, "areaSqft": 1850,
                 "latitude": 28.4421, "longitude": 77.1003,
                 "details": {"bhk": 3, "bathrooms": 3, "furnishing": "semi", "floor": 7, "totalFloors": 18, "parkingSpots": 1,
                             "ageYears": 4, "facing": "east", "securityDeposit": 150000, "maintenancePerMonth": 6000,
                             "availableFrom": "2026-12-01"},
                 "photos": %s}""".formatted(locality("Golf Course Road"), photos);
    }

    private String photos(String dealer) {
        return TestPhotos.photosJson(TestPhotos.uploadSome(mvc, json, dealer, 4));
    }

    private long locality(String name) {
        return jdbc.queryForObject("""
                select l.id from localities l join cities c on c.id = l.city_id where c.code = 'GGN' and l.name = ?""", Long.class, name);
    }

    private String approvedDealer() {
        JsonNode dealer = signUp(true);
        long adminId = jdbc.queryForObject("insert into admins (email, name, phone) values (?, 'Listing Test Admin', ?) returning id",
                Long.class, "listings" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test",
                "+9192" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
        reviews.approve(dealer.get("account").get("accountId").asLong(), adminId);
        return dealer.get("accessToken").asString();
    }

    private JsonNode signUp(boolean dealer) {
        String mobile = "92" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "listing" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
        String extra = dealer ? ", \"companyName\": \"Kumar Realty\", \"reraNumber\": \"A51900012345\"" : "";
        var started = mvc.post().uri("/api/v1/auth/signup/" + (dealer ? "dealer" : "customer")).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Ravi Kumar", "email": "%s", "mobile": "%s", "mobileCountryCode": "IN",
                         "password": "a long enough password", "acceptedPolicyIds": %s%s}"""
                        .formatted(email, mobile, consents.currentPolicies().stream().map(Policy::id).toList(), extra))
                .exchange();
        assertThat(started).hasStatus(200);
        var code = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeastOnce()).sendOneTimeCode(eq(Channel.SMS), eq("+91" + mobile), code.capture(), eq(CodePurpose.SIGN_UP));
        var verified = mvc.post().uri("/api/v1/auth/signup/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"signupId": "%s", "code": "%s"}""".formatted(read(started).get("signupId").asString(), code.getValue()))
                .exchange();
        assertThat(verified).hasStatus(200);
        return read(verified);
    }

    private MvcTestResult post(String uri, String body, String token) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private MvcTestResult put(String uri, String body, String token) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private JsonNode read(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
