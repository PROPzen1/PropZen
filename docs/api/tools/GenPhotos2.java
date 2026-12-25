import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

public class GenPhotos2 {
    public static void main(String[] args) throws Exception {
        String[] names = {"rental-living", "rental-bedroom", "rental-kitchen", "rental-balcony", "office-desks", "office-cabin",
                "office-meeting", "office-reception", "studio-room", "studio-kitchen", "studio-bath", "studio-view"};
        Color[] colors = {new Color(0x6B8F71), new Color(0x8C6D9E), new Color(0xB5793A), new Color(0x3F7CAC)};
        for (int i = 0; i < names.length; i++) {
            int w = 2000, h = 1500;
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics();
            g.setPaint(new GradientPaint(0, 0, colors[i % colors.length], w, h, Color.WHITE));
            g.fillRect(0, 0, w, h);
            g.setColor(Color.DARK_GRAY);
            g.setFont(new Font("SansSerif", Font.BOLD, 140));
            g.drawString(names[i], 160, h / 2);
            g.dispose();
            ImageIO.write(image, "jpg", dir(args[0]).resolve(names[i] + ".jpg").toFile());
        }
    }

    static Path dir(String path) {
        return Path.of(path);
    }
}
