package com.propzen.media.internal.jobs;

import com.propzen.media.internal.domain.Photo.Version;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.coobird.thumbnailator.Thumbnails;

/**
 * Checks that bytes really are a JPEG photo and makes the web versions. The versions are built from the pixels
 * only, so nothing else in the file (GPS location, camera details, dates) is carried over. The photo isn't
 * rotated.
 */
class PhotoResizer {

    private static final float JPEG_QUALITY = 0.82f;

    private final long maxPixels;

    PhotoResizer(long maxPixels) {
        this.maxPixels = maxPixels;
    }

    /**
     * @throws PhotoRejected if the bytes aren't a usable JPEG photo; trying again won't help
     */
    Result resize(byte[] bytes) throws PhotoRejected {
        // A JPEG always starts with FF D8 FF, whatever the file was called or claimed to be.
        if (bytes.length < 3 || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8 || (bytes[2] & 0xFF) != 0xFF) {
            throw new PhotoRejected("This file isn't a JPEG photo.");
        }
        BufferedImage image = decode(bytes);
        Map<Version, byte[]> versions = new EnumMap<>(Version.class);
        for (Version version : Version.values()) {
            versions.put(version, encode(image, version.longestSide()));
        }
        return new Result(image.getWidth(), image.getHeight(), versions);
    }

    private BufferedImage decode(byte[] bytes) throws PhotoRejected {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("jpeg");
        ImageReader reader = readers.next();
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            // Ignore metadata: it's never needed and is where GPS and other details live.
            reader.setInput(in, true, true);
            // The header gives the size without decoding, so a huge "image bomb" is refused before it fills memory.
            long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
            if (pixels > maxPixels) {
                throw new PhotoRejected("This photo is too large (over %d megapixels). Please use a smaller version."
                        .formatted(maxPixels / 1_000_000));
            }
            return reader.read(0);
        } catch (IOException | RuntimeException e) {
            throw new PhotoRejected("We couldn't read this photo. Please save it again as a JPEG and add it again.");
        } finally {
            reader.dispose();
        }
    }

    // Never enlarged: a small photo's versions are simply that size.
    private static byte[] encode(BufferedImage image, int longestSide) {
        int target = Math.min(longestSide, Math.max(image.getWidth(), image.getHeight()));
        var out = new ByteArrayOutputStream();
        try {
            Thumbnails.of(image).size(target, target).outputFormat("jpg").outputQuality(JPEG_QUALITY).toOutputStream(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    record Result(int width, int height, Map<Version, byte[]> versions) {
    }

    static class PhotoRejected extends Exception {
        PhotoRejected(String reasonForDealer) {
            super(reasonForDealer);
        }
    }
}
