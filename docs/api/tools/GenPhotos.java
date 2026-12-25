import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

public class GenPhotos {
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        String[][] specs = {{"living-room", "4000", "3000"}, {"bedroom", "3000", "4000"}, {"kitchen", "2400", "1600"},
                {"balcony", "1600", "1200"}, {"view", "1200", "800"}, {"plot-1", "2000", "1500"}, {"plot-2", "2000", "1500"},
                {"plot-3", "2000", "1500"}, {"plot-4", "640", "480"}, {"extra", "1800", "1200"}};
        Color[] colors = {new Color(0x8E6E53), new Color(0x5B7DB1), new Color(0xC9A227), new Color(0x4F8A5B), new Color(0x2E5E8C)};
        for (int i = 0; i < specs.length; i++) {
            int w = Integer.parseInt(specs[i][1]), h = Integer.parseInt(specs[i][2]);
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics();
            g.setPaint(new GradientPaint(0, 0, colors[i % colors.length], w, h, Color.WHITE));
            g.fillRect(0, 0, w, h);
            g.setColor(Color.DARK_GRAY);
            g.setFont(new Font("SansSerif", Font.BOLD, Math.max(24, w / 12)));
            g.drawString(specs[i][0], w / 10, h / 2);
            g.dispose();
            var out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            byte[] bytes = out.toByteArray();
            if (i == 0) { // a phone-style EXIF block with a GPS marker, to show it's dropped from web versions
                byte[] payload = "Exif\0\0GPS 28.4421N 77.1003E (demo marker)".getBytes("ISO-8859-1");
                var withExif = new ByteArrayOutputStream();
                withExif.write(bytes, 0, 2);
                withExif.write(new byte[]{(byte) 0xFF, (byte) 0xE1, (byte) ((payload.length + 2) >> 8), (byte) ((payload.length + 2) & 0xFF)});
                withExif.write(payload);
                withExif.write(bytes, 2, bytes.length - 2);
                bytes = withExif.toByteArray();
            }
            Files.write(dir.resolve(specs[i][0] + ".jpg"), bytes);
        }
        Files.writeString(dir.resolve("not-a-photo.jpg"), "This is a text file renamed to .jpg, not a photo.");
    }
}
