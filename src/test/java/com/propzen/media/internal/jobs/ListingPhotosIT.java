package com.propzen.media.internal.jobs;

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
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.imageio.ImageIO;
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
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Listing photos end to end against MinIO, the local stand-in for S3: upload links, direct uploads, checks at
 * submit, processing, and editing the photo list. Background workers are off in tests, so jobs are run by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ListingPhotosIT {

    private static final String BUCKET = "propzen-test-photos";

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

    @Autowired
    private S3Client s3;

    @Autowired
    private ProcessPhotoHandler processPhoto;

    @Autowired
    private DeletePhotoFilesHandler deletePhotoFiles;

    @MockitoBean
    private Notifications notifications;

    @Test
    void uploadLinksAreForApprovedDealersAndJpegsUpTo10Mb() {
        var pending = links(signUp(true).get("accessToken").asString(), "image/jpeg", 1000);
        assertThat(pending).hasStatus(403);
        assertThat(pending).bodyJson().extractingPath("$.code").isEqualTo("dealer_not_approved");

        String dealer = approvedDealer();
        assertThat(links(dealer, "image/png", 1000)).bodyJson().extractingPath("$.errors['files[0].contentType']")
                .isEqualTo("Only JPEG photos are accepted for now.");
        assertThat(links(dealer, "image/jpeg", 10 * 1024 * 1024 + 1)).bodyJson().extractingPath("$.errors['files[0].sizeBytes']")
                .isEqualTo("Each photo can be at most 10 MB.");

        var ok = links(dealer, "image/jpeg", 1000);
        assertThat(ok).hasStatus(200);
        assertThat(ok).bodyJson().extractingPath("$.uploads[0].uploadKey").asString().matches("^uploads/\\d+/[0-9a-f-]{36}\\.jpg$");
        assertThat(ok).bodyJson().extractingPath("$.uploads[0].method").isEqualTo("PUT");
        assertThat(ok).bodyJson().extractingPath("$.uploads[0].headers['Content-Type']").isEqualTo("image/jpeg");
        assertThat(jdbc.queryForObject("select count(*) from property_photos where upload_key = ?", Long.class,
                read(ok).get("uploads").get(0).get("uploadKey").asString())).as("no rows until a listing uses it").isZero();
    }

    @Test
    void aLinkAcceptsOnlyTheExactFileItWasMadeFor() {
        String dealer = approvedDealer();
        byte[] photo = TestPhotos.jpeg(64, 48);
        JsonNode upload = read(links(dealer, "image/jpeg", photo.length)).get("uploads").get(0);
        String url = upload.get("uploadUrl").asString();

        byte[] bigger = new byte[photo.length + 10];
        System.arraycopy(photo, 0, bigger, 0, photo.length);
        assertThat(TestPhotos.put(url, bigger)).as("a different size").isEqualTo(403);
        assertThat(TestPhotos.put(url.replace(".jpg?", "x.jpg?"), photo)).as("a different file name").isEqualTo(403);
        assertThat(TestPhotos.put(url, photo)).isEqualTo(200);

        String publicUrl = "http://localhost:9000/" + BUCKET + "/" + upload.get("uploadKey").asString();
        assertThat(TestPhotos.getAnonymously(publicUrl).statusCode()).as("uploads are private").isEqualTo(403);
    }

    @Test
    void tooManyLinksInTenMinutesAreRefused() {
        String dealer = approvedDealer();
        String fifteen = "{\"files\": " + "{\"contentType\": \"image/jpeg\", \"sizeBytes\": 1000}, ".repeat(15)
                .replaceAll(", $", "").transform(list -> "[" + list + "]") + "}";
        for (int i = 0; i < 4; i++) {
            assertThat(post("/api/v1/dealer/photos/upload-links", fifteen, dealer)).hasStatus(200);
        }
        var sixtyFirst = links(dealer, "image/jpeg", 1000);
        assertThat(sixtyFirst).hasStatus(429);
        assertThat(sixtyFirst).bodyJson().extractingPath("$.code").isEqualTo("too_many_requests");
    }

    @Test
    void aListingNeedsFourToFifteenOfTheDealersOwnFinishedUploads() {
        String dealer = approvedDealer();
        String otherDealer = approvedDealer();
        List<String> mine = TestPhotos.uploadSome(mvc, json, dealer, 3);
        String theirs = TestPhotos.uploadSome(mvc, json, otherDealer, 1).getFirst();
        String neverUploaded = mine.getFirst().replaceAll("[0-9a-f-]{36}", "00000000-0000-0000-0000-000000000000");

        var tooFew = post("/api/v1/dealer/listings", listing(mine), dealer);
        assertThat(tooFew).hasStatus(400);
        assertThat(tooFew).bodyJson().extractingPath("$.errors.photos").isEqualTo("Add 4 to 15 photos.");

        var problems = read(post("/api/v1/dealer/listings", listing(List.of(mine.get(0), mine.get(0), theirs, neverUploaded)), dealer))
                .get("errors");
        assertThat(problems.has("photos")).isFalse();
        assertThat(problems.has("photos[0]")).isFalse();
        assertThat(problems.get("photos[1]").asString()).isEqualTo("This photo is in the list twice.");
        assertThat(problems.get("photos[2]").asString()).isEqualTo("This isn't one of your uploads. Please add the photo again.");
        assertThat(problems.get("photos[3]").asString()).isEqualTo("This photo hasn't finished uploading. Please add it again.");

        List<String> four = new ArrayList<>(mine);
        four.add(TestPhotos.uploadSome(mvc, json, dealer, 1).getFirst());
        assertThat(post("/api/v1/dealer/listings", listing(four), dealer)).hasStatus(200);
        assertThat(post("/api/v1/dealer/listings", listing(four), dealer)).bodyJson().extractingPath("$.errors['photos[0]']")
                .isEqualTo("This photo is already used in a listing. Please upload it again.");
    }

    @Test
    void processingMakesThreeSizesKeepsTheOriginalUnchangedAndDropsLocationData() throws IOException {
        String dealer = approvedDealer();
        byte[] withGps = TestPhotos.jpegWithExif(2400, 1600, "GPS-28.4421-77.1003-SECRET");
        byte[] small = TestPhotos.jpeg(200, 100);
        List<String> keys = TestPhotos.upload(mvc, json, dealer, List.of(withGps, small, TestPhotos.jpeg(64, 48), TestPhotos.jpeg(64, 48)));
        JsonNode listing = read(post("/api/v1/dealer/listings", listing(keys), dealer));
        JsonNode cover = listing.get("photos").get(0);
        assertThat(cover.get("status").asString()).isEqualTo("processing");
        assertThat(cover.get("urls").isNull()).isTrue();

        processAll(listing);
        processAll(listing); // a job delivered twice is harmless

        JsonNode photos = read(get("/api/v1/dealer/listings/" + listing.get("id").asLong(), dealer)).get("photos");
        JsonNode ready = photos.get(0);
        assertThat(ready.get("status").asString()).isEqualTo("ready");
        assertThat(ready.get("width").asInt()).isEqualTo(2400);
        assertThat(ready.get("height").asInt()).isEqualTo(1600);
        assertSize(ready.get("urls").get("thumb").asString(), 320, 213);
        assertSize(ready.get("urls").get("medium").asString(), 800, 533);
        assertSize(ready.get("urls").get("large").asString(), 1600, 1067);
        for (String version : List.of("thumb", "medium", "large")) {
            byte[] bytes = TestPhotos.getAnonymously(ready.get("urls").get(version).asString()).body();
            assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).as(version + " has no location data").doesNotContain("SECRET");
        }
        assertSize(photos.get(1).get("urls").get("large").asString(), 200, 100); // never enlarged

        String folder = jdbc.queryForObject("select photo_key from property_photos where id = ?", String.class, ready.get("id").asLong());
        byte[] original = s3.getObjectAsBytes(request -> request.bucket(BUCKET).key(folder + "/original.jpg")).asByteArray();
        assertThat(original).as("the original is kept byte for byte").isEqualTo(withGps);
        assertThat(TestPhotos.getAnonymously("http://localhost:9000/" + BUCKET + "/" + folder + "/original.jpg").statusCode())
                .as("originals are private").isEqualTo(403);
        assertThat(exists(keys.getFirst())).as("the upload is deleted once copied").isFalse();
    }

    @Test
    void aFileThatIsntAJpegIsMarkedFailedWithAReason() {
        String dealer = approvedDealer();
        byte[] fake = "this is a text file pretending to be a photo".getBytes(StandardCharsets.UTF_8);
        List<String> keys = TestPhotos.upload(mvc, json, dealer, List.of(fake, TestPhotos.jpeg(64, 48), TestPhotos.jpeg(64, 48), TestPhotos.jpeg(64, 48)));
        JsonNode listing = read(post("/api/v1/dealer/listings", listing(keys), dealer));

        processAll(listing);

        JsonNode failed = read(get("/api/v1/dealer/listings/" + listing.get("id").asLong(), dealer)).get("photos").get(0);
        assertThat(failed.get("status").asString()).isEqualTo("failed");
        assertThat(failed.get("failureReason").asString()).isEqualTo("This file isn't a JPEG photo.");
        assertThat(failed.get("urls").isNull()).isTrue();
    }

    @Test
    void editingReordersKeepsAddsAndRemovesPhotos() {
        String dealer = approvedDealer();
        JsonNode listing = read(post("/api/v1/dealer/listings", listing(TestPhotos.uploadSome(mvc, json, dealer, 4)), dealer));
        processAll(listing);
        long id = listing.get("id").asLong();
        JsonNode before = listing.get("photos");
        long a = before.get(0).get("id").asLong();
        long b = before.get(1).get("id").asLong();
        long c = before.get(2).get("id").asLong();
        long d = before.get(3).get("id").asLong();
        String aFolder = jdbc.queryForObject("select photo_key from property_photos where id = ?", String.class, a);
        String added = TestPhotos.uploadSome(mvc, json, dealer, 1).getFirst();

        var edited = put("/api/v1/dealer/listings/" + id, form("""
                [{"id": %d}, {"id": %d}, {"uploadKey": "%s"}, {"id": %d}]""".formatted(d, b, added, c)), dealer);

        assertThat(edited).hasStatus(200);
        JsonNode after = read(edited).get("photos");
        assertThat(after.get(0).get("id").asLong()).as("new cover").isEqualTo(d);
        assertThat(after.get(1).get("id").asLong()).isEqualTo(b);
        assertThat(after.get(2).get("status").asString()).isEqualTo("processing");
        assertThat(after.get(3).get("id").asLong()).isEqualTo(c);
        assertThat(jdbc.queryForObject("select count(*) from property_photos where id = ?", Long.class, a)).as("A removed").isZero();

        // The removed photo's files are deleted by a background job; run it as the worker would.
        assertThat(exists(aFolder + "/large.jpg")).isTrue();
        deletePhotoFiles.handle(new DeletePhotoFilesJob(List.of(aFolder + "/original.jpg", aFolder + "/large.jpg",
                aFolder + "/medium.jpg", aFolder + "/thumb.jpg")));
        assertThat(exists(aFolder + "/large.jpg")).isFalse();

        // Another listing's photo can't be pulled in by id.
        JsonNode other = read(post("/api/v1/dealer/listings", listing(TestPhotos.uploadSome(mvc, json, dealer, 4)), dealer));
        long foreign = other.get("photos").get(0).get("id").asLong();
        assertThat(put("/api/v1/dealer/listings/" + id, form("""
                [{"id": %d}, {"id": %d}, {"id": %d}, {"id": %d}]""".formatted(d, b, c, foreign)), dealer))
                .bodyJson().extractingPath("$.errors['photos[3]']").isEqualTo("This photo isn't part of this listing.");
    }

    // --- helpers ---

    private void processAll(JsonNode listing) {
        listing.get("photos").forEach(photo -> processPhoto.handle(new ProcessPhotoJob(photo.get("id").asLong())));
    }

    private static void assertSize(String url, int width, int height) throws IOException {
        HttpResponse<byte[]> response = TestPhotos.getAnonymously(url);
        assertThat(response.statusCode()).as("web versions are public: " + url).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("image/jpeg");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(response.body()));
        assertThat(image.getWidth()).isEqualTo(width);
        assertThat(image.getHeight()).isEqualTo(height);
    }

    private boolean exists(String key) {
        try {
            s3.headObject(request -> request.bucket(BUCKET).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    private String listing(List<String> uploadKeys) {
        return form(TestPhotos.photosJson(uploadKeys));
    }

    private String form(String photos) {
        long locality = jdbc.queryForObject("""
                select l.id from localities l join cities c on c.id = l.city_id where c.code = 'GGN' and l.name = 'Sohna Road'""", Long.class);
        return """
                {"purpose": "sale", "propertyType": "plot", "title": "Corner plot on Sohna Road",
                 "description": "East facing corner plot in a gated society, close to the main road.",
                 "localityId": %d, "price": 12500000, "areaSqft": 2700, "latitude": 28.3900, "longitude": 77.0500,
                 "details": {"plotLengthFt": 60, "plotWidthFt": 45}, "photos": %s}""".formatted(locality, photos);
    }

    private MvcTestResult links(String token, String contentType, long size) {
        return post("/api/v1/dealer/photos/upload-links", """
                {"files": [{"contentType": "%s", "sizeBytes": %d}]}""".formatted(contentType, size), token);
    }

    private String approvedDealer() {
        JsonNode dealer = signUp(true);
        long adminId = jdbc.queryForObject("insert into admins (email, name, phone) values (?, 'Photo Test Admin', ?) returning id",
                Long.class, "photos" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test",
                "+9193" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
        reviews.approve(dealer.get("account").get("accountId").asLong(), adminId);
        return dealer.get("accessToken").asString();
    }

    private JsonNode signUp(boolean dealer) {
        String mobile = "93" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        String email = "photos" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@example.com";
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
