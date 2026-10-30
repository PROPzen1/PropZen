package com.propzen.media.internal.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.propzen.media.internal.domain.Photo.Version;
import com.propzen.testsupport.TestPhotos;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PhotoResizerTests {

    private final PhotoResizer resizer = new PhotoResizer(40_000_000);

    @Test
    void makesThreeSizesKeepingTheShape() throws Exception {
        var result = resizer.resize(TestPhotos.jpeg(1200, 1800));

        assertThat(result.width()).isEqualTo(1200);
        assertThat(result.height()).isEqualTo(1800);
        assertSize(result.versions().get(Version.THUMB), 213, 320);
        assertSize(result.versions().get(Version.MEDIUM), 533, 800);
        assertSize(result.versions().get(Version.LARGE), 1067, 1600);
    }

    @Test
    void neverEnlargesASmallPhoto() throws Exception {
        var result = resizer.resize(TestPhotos.jpeg(300, 200));

        assertSize(result.versions().get(Version.THUMB), 300, 200);
        assertSize(result.versions().get(Version.LARGE), 300, 200);
    }

    @Test
    void leavesOutEverythingButThePixels() throws Exception {
        var result = resizer.resize(TestPhotos.jpegWithExif(400, 300, "GPS-SECRET"));

        result.versions().values().forEach(bytes ->
                assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain("GPS-SECRET").doesNotContain("Exif"));
    }

    @Test
    void refusesFilesThatArentJpegs() {
        assertThatThrownBy(() -> resizer.resize("<html>not a photo</html>".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(PhotoResizer.PhotoRejected.class).hasMessage("This file isn't a JPEG photo.");
    }

    @Test
    void refusesABrokenJpeg() {
        byte[] broken = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, 0x03};

        assertThatThrownBy(() -> resizer.resize(broken))
                .isInstanceOf(PhotoResizer.PhotoRejected.class).hasMessageStartingWith("We couldn't read this photo.");
    }

    @Test
    void refusesHugePhotosBeforeDecodingThem() {
        var tiny = new PhotoResizer(10_000);

        assertThatThrownBy(() -> tiny.resize(TestPhotos.jpeg(200, 100)))
                .isInstanceOf(PhotoResizer.PhotoRejected.class).hasMessageStartingWith("This photo is too large");
    }

    private static void assertSize(byte[] jpeg, int width, int height) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertThat(image.getWidth()).isEqualTo(width);
        assertThat(image.getHeight()).isEqualTo(height);
    }
}
