import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

/**
 * Draws the Abyss Pick's 6 looks (our own pixel art, 16x16): iron, gold, diamond, light blade, plasma (animated),
 * void scythe (animated). Run: java tools/TextureGen.java   (writes into common/src/main/resources/...)
 */
public class TextureGen {
    static final String OUT = "common/src/main/resources/assets/drillionaire/textures/item/";

    record Palette(int light, int mid, int dark, int handle, int handleDark) {}

    public static void main(String[] args) throws IOException {
        new File(OUT).mkdirs();
        int wood = 0x8A5A2E, woodDark = 0x5C3A1C;
        write("abyss_pick_0", frames(new Palette(0xE8E8E8, 0xB4B4B4, 0x6E6E6E, wood, woodDark), false, 1, 0));
        write("abyss_pick_1", frames(new Palette(0xFFF4A3, 0xF1BE2C, 0xA06A12, wood, woodDark), false, 1, 0));
        write("abyss_pick_2", frames(new Palette(0xCFFFFA, 0x3FD9D0, 0x168A86, wood, woodDark), false, 1, 0));
        write("abyss_pick_3", frames(new Palette(0xFFFFFF, 0xFFF2B0, 0xF0B83A, 0x2B2440, 0x1A1428), false, 1, 0));
        write("abyss_pick_4", frames(null, false, 8, 4));
        write("abyss_pick_5", frames(null, true, 8, 5));
        mcmeta("abyss_pick_4");
        mcmeta("abyss_pick_5");
        System.out.println("written to " + OUT);
    }

    static Palette animated(int tier, int f, int n) {
        if (tier == 4) {   // plasma: magenta -> cyan and back
            float t = (float) Math.sin(Math.PI * f / n);
            float hue = 0.83f + 0.33f * t;
            int mid = Color.HSBtoRGB(hue % 1f, 0.75f, 1f) & 0xFFFFFF;
            int dark = Color.HSBtoRGB(hue % 1f, 0.9f, 0.55f) & 0xFFFFFF;
            return new Palette(0xFFFFFF, mid, dark, 0x20203A, 0x121224);
        }
        float pulse = (float) (0.5 + 0.5 * Math.sin(2 * Math.PI * f / n));   // void: a purple pulse
        int mid = lerp(0x7A2BD0, 0xB060FF, pulse);
        return new Palette(lerp(0xFF9CFF, 0xFFFFFF, pulse), mid, 0x2A0A44, 0x141018, 0x0A080C);
    }

    static int lerp(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    /** A strip of n 16x16 frames stacked vertically (n = 1: a still image). */
    static BufferedImage frames(Palette still, boolean scythe, int n, int tier) {
        BufferedImage img = new BufferedImage(16, 16 * n, BufferedImage.TYPE_INT_ARGB);
        Random rnd = new Random(tier * 31L);
        for (int f = 0; f < n; f++) {
            Palette p = still != null ? still : animated(tier, f, n);
            draw(img, f * 16, p, scythe);
            if (tier == 5) {   // sparkles along the blade
                for (int s = 0; s < 3; s++) {
                    int x = rnd.nextInt(16), y = rnd.nextInt(16);
                    if ((img.getRGB(x, f * 16 + y) >>> 24) != 0 && head(x, y, scythe) > 0) img.setRGB(x, f * 16 + y, 0xFFFFE0FF);
                }
            }
        }
        return img;
    }

    /** 0 = not head, 1 = dark (inner edge), 2 = mid, 3 = light (outer edge). The head is an arc around (0, 16). */
    static int head(int x, int y, boolean scythe) {
        double dx = x + 0.5, dy = 16 - (y + 0.5);
        double d = Math.sqrt(dx * dx + dy * dy);
        double theta = Math.toDegrees(Math.atan2(dy, dx));   // 0 = bottom right end, 90 = top left end
        if (theta < 5 || theta > 85) return 0;
        double inner, outer;
        if (scythe) {   // one long blade towards the top left, thick near the handle, sharp at the tip
            if (theta < 30) return 0;
            double k = (theta - 30) / 55;
            inner = 9.6 + 4.6 * Math.pow(k, 1.3);
            outer = 15.4 - 0.6 * k;
        } else {
            double k = Math.abs(theta - 45) / 45;
            inner = 10.2 + 3.0 * Math.pow(k, 1.2);
            outer = 15.1 - 1.4 * Math.pow(k, 2);
        }
        if (d < inner || d > outer) return 0;
        if (d > outer - 1) return 3;
        if (d < inner + 1) return 1;
        return 2;
    }

    static void draw(BufferedImage img, int oy, Palette p, boolean scythe) {
        // the handle: from the bottom left corner up into the head
        int len = scythe ? 10 : 9;
        for (int i = 0; i < len; i++) {
            int x = 1 + i, y = 14 - i;
            if (y < 0) break;
            img.setRGB(x, oy + y, 0xFF000000 | p.handle());
            if (y + 1 < 16) img.setRGB(x, oy + y + 1, 0xFF000000 | p.handleDark());
        }
        img.setRGB(0, oy + 15, 0xFF000000 | p.handleDark());
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int h = head(x, y, scythe);
                if (h == 0) continue;
                int c = h == 3 ? p.light() : h == 2 ? p.mid() : p.dark();
                img.setRGB(x, oy + y, 0xFF000000 | c);
            }
        }
    }

    static void write(String name, BufferedImage img) throws IOException {
        ImageIO.write(img, "png", new File(OUT + name + ".png"));
    }

    static void mcmeta(String name) throws IOException {
        Files.writeString(new File(OUT + name + ".png.mcmeta").toPath(), "{\n  \"animation\": {\n    \"frametime\": 3\n  }\n}\n");
    }
}
