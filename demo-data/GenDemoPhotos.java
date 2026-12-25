import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Makes the demo listing photos used by {@code V15__demo_data.sql}. TEMPORARY, like the demo data itself.
 *
 * <p>Each photo gets a folder named by a fixed UUID (so the SQL and the files always agree) holding the same four files
 * the real photo worker makes: {@code original.jpg}, {@code large.jpg} (1600 px), {@code medium.jpg} (800 px) and
 * {@code thumb.jpg} (320 px), longest side, never enlarged. It also writes {@code manifest.tsv} with each photo's
 * listing, order, original size and byte count, which is what the SQL needs.
 *
 * <p>Run from the repo root: {@code java demo-data/GenDemoPhotos.java demo-data/photos}
 */
public class GenDemoPhotos {

    record Shot(String listing, String scene, String caption, int width, int height) {
    }

    static final List<Shot> SHOTS = List.of(
            new Shot("L1", "exterior", "Tower, DLF The Crest", 2000, 1500),
            new Shot("L1", "living", "Living room", 2000, 1500),
            new Shot("L1", "bedroom", "Master bedroom", 1500, 2000),
            new Shot("L1", "kitchen", "Modular kitchen", 2000, 1500),
            new Shot("L1", "balcony", "Balcony, golf course view", 2000, 1500),
            new Shot("L2", "living", "Living room", 2000, 1500),
            new Shot("L2", "bedroom", "Bedroom", 2000, 1500),
            new Shot("L2", "kitchen", "Kitchen", 2000, 1500),
            new Shot("L2", "bathroom", "Bathroom", 1500, 2000),
            new Shot("L2", "balcony", "Balcony", 2000, 1500),
            new Shot("L3", "exterior", "Tower and gardens", 2000, 1500),
            new Shot("L3", "living", "Living and dining", 2000, 1500),
            new Shot("L3", "bedroom", "Bedroom", 2000, 1500),
            new Shot("L3", "kitchen", "Kitchen", 2000, 1500),
            new Shot("L4", "reception", "Reception", 2000, 1500),
            new Shot("L4", "workstations", "Open workstations", 2000, 1500),
            new Shot("L4", "cabin", "Manager cabin", 2000, 1500),
            new Shot("L4", "meeting", "Meeting room", 2000, 1500),
            new Shot("L5", "plot", "Plot, front view", 2000, 1500),
            new Shot("L5", "plot", "Plot, side view", 2000, 1500),
            new Shot("L5", "road", "Approach road", 2000, 1500),
            new Shot("L5", "park", "Township park", 2000, 1500),
            new Shot("L6", "living", "Living room", 2000, 1500),
            new Shot("L6", "bedroom", "Bedroom", 2000, 1500),
            new Shot("L6", "kitchen", "Kitchen", 2000, 1500),
            new Shot("L6", "bathroom", "Bathroom", 1500, 2000));

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "demo-data/photos");
        Files.createDirectories(out);
        List<String> manifest = new ArrayList<>();
        manifest.add("photo_id\tlisting\tsort_order\twidth\theight\tsize_bytes\tcaption");
        int order = 0;
        String previous = "";
        for (Shot shot : SHOTS) {
            order = shot.listing().equals(previous) ? order + 1 : 0;
            previous = shot.listing();
            UUID id = UUID.nameUUIDFromBytes(("propzen-demo-" + shot.listing() + "-" + order).getBytes(StandardCharsets.UTF_8));
            Path dir = out.resolve(id.toString());
            Files.createDirectories(dir);

            BufferedImage original = draw(shot);
            byte[] originalBytes = jpeg(original, 0.88f);
            Files.write(dir.resolve("original.jpg"), originalBytes);
            Files.write(dir.resolve("large.jpg"), jpeg(scale(original, 1600), 0.85f));
            Files.write(dir.resolve("medium.jpg"), jpeg(scale(original, 800), 0.82f));
            Files.write(dir.resolve("thumb.jpg"), jpeg(scale(original, 320), 0.80f));
            manifest.add(String.join("\t", id.toString(), shot.listing(), String.valueOf(order),
                    String.valueOf(shot.width()), String.valueOf(shot.height()), String.valueOf(originalBytes.length),
                    shot.caption()));
        }
        Files.write(out.resolve("manifest.tsv"), manifest, StandardCharsets.UTF_8);
        manifest.forEach(System.out::println);
    }

    // ---------------------------------------------------------------- drawing

    static BufferedImage draw(Shot shot) {
        int w = shot.width(), h = shot.height();
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        switch (shot.scene()) {
            case "exterior" -> exterior(g, w, h);
            case "plot", "road", "park" -> outdoor(g, w, h, shot.scene());
            default -> room(g, w, h, shot.scene());
        }
        label(g, w, h, shot);
        g.dispose();
        return image;
    }

    static void sky(Graphics2D g, int w, int horizon) {
        g.setPaint(new GradientPaint(0, 0, new Color(0x5B9BD5), 0, horizon, new Color(0xDCEBF7)));
        g.fillRect(0, 0, w, horizon);
        g.setColor(new Color(255, 255, 255, 200));
        g.fillOval(w / 8, horizon / 6, w / 6, horizon / 8);
        g.fillOval(w / 5, horizon / 7, w / 7, horizon / 9);
        g.fillOval(w * 3 / 5, horizon / 4, w / 5, horizon / 9);
    }

    static void exterior(Graphics2D g, int w, int h) {
        int horizon = h * 3 / 4;
        sky(g, w, horizon);
        g.setColor(new Color(0x7DAA6A));
        g.fillRect(0, horizon, w, h - horizon);
        int[][] towers = {{w / 10, h / 5, w / 5}, {w * 2 / 5, h / 9, w / 5}, {w * 7 / 10, h / 4, w / 6}};
        for (int[] t : towers) {
            int x = t[0], top = t[1], tw = t[2];
            g.setPaint(new GradientPaint(x, 0, new Color(0xE8E1D5), x + tw, 0, new Color(0xB9AE9C)));
            g.fillRect(x, top, tw, horizon - top);
            g.setColor(new Color(0x41607A));
            for (int y = top + 30; y < horizon - 60; y += 70) {
                for (int col = x + 20; col < x + tw - 40; col += 60) {
                    g.fillRect(col, y, 36, 44);
                }
            }
        }
        g.setColor(new Color(0x3E7B3A));
        for (int x = 40; x < w; x += 160) {
            g.fillOval(x, horizon - 70, 120, 120);
        }
    }

    static void outdoor(Graphics2D g, int w, int h, String scene) {
        int horizon = h / 2;
        sky(g, w, horizon);
        g.setColor(scene.equals("park") ? new Color(0x6FAF5C) : new Color(0xC8A878));
        g.fillRect(0, horizon, w, h - horizon);
        if (scene.equals("road")) {
            g.setColor(new Color(0x5A5A5A));
            g.fillPolygon(new int[] {w * 2 / 5, w * 3 / 5, w, 0}, new int[] {horizon, horizon, h, h}, 4);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(14, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {60, 50}, 0));
            g.drawLine(w / 2, horizon, w / 2, h);
        } else if (scene.equals("plot")) {
            g.setColor(new Color(0xF2F2F2));
            g.setStroke(new BasicStroke(10));
            g.drawPolygon(new int[] {w / 5, w * 4 / 5, w * 9 / 10, w / 10}, new int[] {horizon + h / 10, horizon + h / 10, h - h / 10, h - h / 10}, 4);
            g.setColor(new Color(0x8A6B45));
            for (int x = w / 10; x <= w * 9 / 10; x += w / 10) {
                g.fillRect(x, h - h / 10 - 40, 16, 60);
            }
        }
        g.setColor(new Color(0x3E7B3A));
        for (int x = 20; x < w; x += 220) {
            g.fillOval(x, horizon - 90, 150, 150);
        }
    }

    static void room(Graphics2D g, int w, int h, String scene) {
        Color wall = switch (scene) {
            case "bedroom" -> new Color(0xE9DCCB);
            case "kitchen" -> new Color(0xF1EEE7);
            case "bathroom" -> new Color(0xDDE8EC);
            case "reception", "workstations", "cabin", "meeting" -> new Color(0xE4E7EB);
            default -> new Color(0xEFE6D8);
        };
        int floorY = h * 2 / 3;
        g.setPaint(new GradientPaint(0, 0, wall, 0, floorY, wall.darker()));
        g.fillRect(0, 0, w, floorY);
        g.setPaint(new GradientPaint(0, floorY, new Color(0xB08A5A), 0, h, new Color(0x7A5B37)));
        g.fillRect(0, floorY, w, h - floorY);

        // A window with sky.
        int wx = w / 12, wy = h / 8, ww = w / 3, wh = floorY / 2;
        g.setPaint(new GradientPaint(wx, wy, new Color(0x7FB6E6), wx, wy + wh, new Color(0xE3F0FA)));
        g.fillRect(wx, wy, ww, wh);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(12));
        g.drawRect(wx, wy, ww, wh);
        g.drawLine(wx + ww / 2, wy, wx + ww / 2, wy + wh);

        switch (scene) {
            case "living", "balcony" -> {
                g.setColor(new Color(0x56708A));
                g.fillRoundRect(w / 2, floorY - h / 8, w * 2 / 5, h / 6, 40, 40);
                g.setColor(new Color(0x445A70));
                g.fillRoundRect(w / 2, floorY - h / 5, w * 2 / 5, h / 10, 40, 40);
                g.setColor(new Color(0x8C6A45));
                g.fillRect(w / 2 + w / 12, floorY + h / 14, w / 4, h / 30);
            }
            case "bedroom" -> {
                g.setColor(Color.WHITE);
                g.fillRoundRect(w / 2 - w / 20, floorY - h / 9, w * 9 / 20, h / 5, 30, 30);
                g.setColor(new Color(0x9C7A5B));
                g.fillRect(w / 2 - w / 20, floorY - h / 4, w / 30, h / 4 + h / 10);
                g.setColor(new Color(0xC9B6E4));
                g.fillRoundRect(w / 2, floorY - h / 14, w / 3, h / 12, 20, 20);
            }
            case "kitchen" -> {
                g.setColor(new Color(0x4F6D7A));
                g.fillRect(w / 2, floorY - h / 5, w * 9 / 20, h / 5);
                g.setColor(new Color(0xD9D4CC));
                g.fillRect(w / 2, floorY - h / 5 - 20, w * 9 / 20, 24);
                g.setColor(new Color(0x4F6D7A));
                g.fillRect(w / 2, h / 8, w * 9 / 20, h / 6);
            }
            case "bathroom" -> {
                g.setColor(Color.WHITE);
                g.fillRoundRect(w / 2, floorY - h / 6, w / 3, h / 6, 60, 60);
                g.setColor(new Color(0xB8C7CC));
                g.fillRect(w / 2 + w / 12, h / 6, w / 6, h / 5);
            }
            default -> { // offices
                g.setColor(new Color(0x6B7A8F));
                for (int x = w / 2; x < w - w / 10; x += w / 7) {
                    g.fillRect(x, floorY - h / 10, w / 9, h / 50);
                    g.fillRect(x + w / 30, floorY - h / 10 - h / 12, w / 25, h / 14);
                }
                g.setColor(new Color(0x3E4A59));
                g.fillRect(w / 2, floorY - h / 22, w * 2 / 5, h / 22);
            }
        }
    }

    static void label(Graphics2D g, int w, int h, Shot shot) {
        int size = Math.max(28, Math.min(w, h) / 22);
        g.setFont(new Font("SansSerif", Font.BOLD, size));
        String text = "DEMO PHOTO  ·  " + shot.listing() + "  ·  " + shot.caption();
        int textWidth = g.getFontMetrics().stringWidth(text);
        int pad = size / 2;
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(pad, h - size * 2 - pad, textWidth + pad * 2, size * 2 - pad / 2, size / 2, size / 2);
        g.setColor(Color.WHITE);
        g.drawString(text, pad * 2, h - size - pad / 2);
    }

    // ---------------------------------------------------------------- files

    static BufferedImage scale(BufferedImage source, int longest) {
        int w = source.getWidth(), h = source.getHeight();
        double factor = Math.min(1.0, (double) longest / Math.max(w, h));
        int tw = Math.max(1, (int) Math.round(w * factor)), th = Math.max(1, (int) Math.round(h * factor));
        BufferedImage target = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, tw, th, null);
        g.dispose();
        return target;
    }

    static byte[] jpeg(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
