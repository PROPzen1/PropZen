package com.propzen.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.imageio.ImageIO;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Real JPEG photos for tests, uploaded the way a browser would: ask the app for links, then send the bytes straight
 * to S3 (MinIO).
 */
public final class TestPhotos {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private TestPhotos() {
    }

    /** A JPEG of the given size, with a random gradient so every photo is different. */
    public static byte[] jpeg(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var random = ThreadLocalRandom.current();
        var graphics = image.createGraphics();
        graphics.setPaint(new GradientPaint(0, 0, new Color(random.nextInt(0xFFFFFF)), width, height, new Color(random.nextInt(0xFFFFFF))));
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        var out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpg", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * A JPEG carrying {@code marker} in an EXIF block, where phones store GPS location. Lets tests check that the
     * web versions don't carry it over.
     */
    public static byte[] jpegWithExif(int width, int height, String marker) {
        byte[] plain = jpeg(width, height);
        byte[] payload = ("Exif\0\0" + marker).getBytes(StandardCharsets.ISO_8859_1);
        int length = payload.length + 2;
        var out = new ByteArrayOutputStream();
        out.write(plain, 0, 2); // FF D8: start of image
        out.write(0xFF);
        out.write(0xE1); // APP1, the EXIF block
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.writeBytes(payload);
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    /** Uploads files as {@code token}'s dealer and returns their upload keys, in order. */
    public static List<String> upload(MockMvcTester mvc, JsonMapper json, String token, List<byte[]> files) {
        StringBuilder body = new StringBuilder("{\"files\": [");
        for (int i = 0; i < files.size(); i++) {
            body.append(i == 0 ? "" : ", ").append("{\"contentType\": \"image/jpeg\", \"sizeBytes\": ").append(files.get(i).length).append('}');
        }
        var links = mvc.post().uri("/api/v1/dealer/photos/upload-links").contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(body.append("]}").toString()).exchange();
        assertThat(links).hasStatus(200);
        JsonNode uploads = json.readTree(links.getResponse().getContentAsByteArray()).get("uploads");
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            JsonNode upload = uploads.get(i);
            assertThat(put(upload.get("uploadUrl").asString(), files.get(i))).as("upload to S3").isEqualTo(200);
            keys.add(upload.get("uploadKey").asString());
        }
        return keys;
    }

    /** Uploads {@code count} small photos. */
    public static List<String> uploadSome(MockMvcTester mvc, JsonMapper json, String token, int count) {
        List<byte[]> files = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            files.add(jpeg(64, 48));
        }
        return upload(mvc, json, token, files);
    }

    /** The {@code photos} list for a listing form. */
    public static String photosJson(List<String> uploadKeys) {
        return uploadKeys.stream().map(key -> "{\"uploadKey\": \"" + key + "\"}").toList().toString();
    }

    /** Sends bytes to a presigned upload link, as a browser would; returns S3's status code. */
    public static int put(String uploadUrl, byte[] bytes) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create(uploadUrl)).header("Content-Type", "image/jpeg")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Reads a URL without any credentials, as a customer's browser would. */
    public static HttpResponse<byte[]> getAnonymously(String url) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
