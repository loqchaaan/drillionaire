import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;

/**
 * Draws the 8 tools' 6 looks each (our own pixel art, 16x16, same tiers as the pick: iron, gold, diamond, light,
 * plasma (animated), void (animated)) and writes their item models with the CustomModelData overrides.
 * Run from drillionaire-src: java tools/ToolTextureGen.java
 * Sprite letters: L/M/D head light/mid/dark, h/H handle, s string or spark, w band (TNT), . empty.
 */
public class ToolTextureGen {
    static final String TEX = "common/src/main/resources/assets/drillionaire/textures/item/";
    static final String MODEL = "common/src/main/resources/assets/drillionaire/models/item/";

    record Palette(int light, int mid, int dark, int handle, int handleDark, int string) {}

    static final Map<String, String[]> SPRITES = Map.of(
            "sword", new String[]{
                    "..............LL",
                    ".............LML",
                    "............LMD.",
                    "...........LMD..",
                    "..........LMD...",
                    ".........LMD....",
                    "........LMD.....",
                    ".......LMD......",
                    "..D...LMD.......",
                    "..DD.LMD........",
                    "...DDMD.........",
                    "....DD..........",
                    "...hDDD.........",
                    "..hH..DD........",
                    ".hH.............",
                    "HH.............."},
            "axe", new String[]{
                    "........LLL.....",
                    ".......LMMML....",
                    "......LMMMMDL...",
                    ".....LMMMMDDL...",
                    ".....LMMMDDh....",
                    "......LMDDhH....",
                    ".......DDhH.....",
                    ".........hH.....",
                    "........hH......",
                    ".......hH.......",
                    "......hH........",
                    ".....hH.........",
                    "....hH..........",
                    "...hH...........",
                    "..hH............",
                    ".HH............."},
            "shovel", new String[]{
                    "............LLL.",
                    "...........LMMML",
                    "...........LMMML",
                    "..........LMMMDL",
                    "...........DMDL.",
                    "..........hDD...",
                    ".........hH.....",
                    "........hH......",
                    ".......hH.......",
                    "......hH........",
                    ".....hH.........",
                    "....hH..........",
                    "...hH...........",
                    "..hH............",
                    ".HH.............",
                    "HH.............."},
            "hammer", new String[]{
                    "......LLLL......",
                    ".....LMMMML.....",
                    "....LMMMMMML....",
                    "...LMMMMMMMDL...",
                    "....DMMMMMDDh...",
                    ".....DDMDDDhH...",
                    "......DDDDhH....",
                    ".........hH.....",
                    "........hH......",
                    ".......hH.......",
                    "......hH........",
                    ".....hH.........",
                    "....hH..........",
                    "...hH...........",
                    "..HH............",
                    ".HH............."},
            "bow", new String[]{
                    "..........LMMD..",
                    "........LMD..s..",
                    ".......LD...s...",
                    "......LD...s....",
                    ".....MD...s.....",
                    ".....M...s......",
                    "....hH..s.......",
                    "....h..s........",
                    "....hHs.........",
                    "....Ms..........",
                    "...Ms...........",
                    "...D............",
                    "..LD............",
                    ".LD.............",
                    "LMD.............",
                    "................"},
            "trident", new String[]{
                    "...........L..L.",
                    "..........LM.LM.",
                    ".........L.MLM..",
                    "............MD.L",
                    "..........MMD.LM",
                    ".........MD..LM.",
                    "........MD...M..",
                    ".......hH.......",
                    "......hH........",
                    ".....hH.........",
                    "....hH..........",
                    "...hH...........",
                    "..hH............",
                    ".hH.............",
                    "hH..............",
                    "H..............."},
            "rod", new String[]{
                    "..............hH",
                    ".............hH.",
                    "............hH.s",
                    "...........hH..s",
                    "..........hH...s",
                    ".........hH....s",
                    "........hH.....s",
                    ".......hH......s",
                    "......hH.......s",
                    ".....hH........L",
                    "....hH........LM",
                    "...hH.........MD",
                    "..MM............",
                    ".MDM............",
                    "MD..............",
                    "D..............."},
            "tnt", new String[]{
                    ".......s........",
                    "......s.s.......",
                    ".......h........",
                    "......h.........",
                    "...LLLLLLLLLL...",
                    "...LMMMMMMMMD...",
                    "...MwwwwwwwwD...",
                    "...MMMMMMMMMD...",
                    "...MMMMMMMMMD...",
                    "...MwwwwwwwwD...",
                    "...MMMMMMMMMD...",
                    "...MMMMMMMMMD...",
                    "...MwwwwwwwwD...",
                    "...DDDDDDDDDD...",
                    "................",
                    "................"});

    public static void main(String[] args) throws IOException {
        new File(TEX).mkdirs();
        new File(MODEL).mkdirs();
        int wood = 0x8A5A2E, woodDark = 0x5C3A1C;
        for (Map.Entry<String, String[]> e : SPRITES.entrySet()) {
            String id = e.getKey();
            String[] sp = e.getValue();
            boolean tnt = id.equals("tnt");
            Palette[] still = {
                    tnt ? new Palette(0xFF7A6A, 0xD8322A, 0x7A1414, 0x3A3A3A, 0x222222, 0xFFE040)
                            : new Palette(0xE8E8E8, 0xB4B4B4, 0x6E6E6E, wood, woodDark, 0xF0F0F0),
                    new Palette(0xFFF4A3, 0xF1BE2C, 0xA06A12, wood, woodDark, 0xFFF4C0),
                    new Palette(0xCFFFFA, 0x3FD9D0, 0x168A86, wood, woodDark, 0xE0FFFF),
                    new Palette(0xFFFFFF, 0xFFF2B0, 0xF0B83A, 0x2B2440, 0x1A1428, 0xFFFFE0)};
            for (int tier = 0; tier < 6; tier++) {
                int n = tier >= 4 ? 8 : 1;
                BufferedImage img = new BufferedImage(16, 16 * n, BufferedImage.TYPE_INT_ARGB);
                for (int f = 0; f < n; f++) draw(img, f * 16, sp, tier < 4 ? still[tier] : animated(tier, f, n), tnt);
                String name = "abyss_" + id + "_" + tier;
                ImageIO.write(img, "png", new File(TEX + name + ".png"));
                if (n > 1) Files.writeString(new File(TEX + name + ".png.mcmeta").toPath(), "{\n  \"animation\": {\n    \"frametime\": 3\n  }\n}\n");
            }
            String parent = id.equals("rod") ? "minecraft:item/handheld_rod" : tnt ? "minecraft:item/generated" : "minecraft:item/handheld";
            StringBuilder base = new StringBuilder("{\n  \"parent\": \"" + parent + "\",\n  \"textures\": {\n    \"layer0\": \"drillionaire:item/abyss_"
                    + id + "_0\"\n  },\n  \"overrides\": [\n");
            for (int tier = 1; tier < 6; tier++) {
                base.append("    { \"predicate\": { \"custom_model_data\": ").append(tier).append(" }, \"model\": \"drillionaire:item/abyss_")
                        .append(id).append("_").append(tier).append("\" }").append(tier < 5 ? ",\n" : "\n");
                Files.writeString(new File(MODEL + "abyss_" + id + "_" + tier + ".json").toPath(),
                        "{\n  \"parent\": \"" + parent + "\",\n  \"textures\": {\n    \"layer0\": \"drillionaire:item/abyss_" + id + "_" + tier + "\"\n  }\n}\n");
            }
            base.append("  ]\n}\n");
            Files.writeString(new File(MODEL + "abyss_" + id + ".json").toPath(), base.toString());
        }
        System.out.println("written to " + TEX + " and " + MODEL);
    }

    /** Plasma (magenta -> cyan) and void (purple pulse), like the pick's top tiers. */
    static Palette animated(int tier, int f, int n) {
        if (tier == 4) {
            float t = (float) Math.sin(Math.PI * f / n);
            float hue = 0.83f + 0.33f * t;
            int mid = Color.HSBtoRGB(hue % 1f, 0.75f, 1f) & 0xFFFFFF;
            int dark = Color.HSBtoRGB(hue % 1f, 0.9f, 0.55f) & 0xFFFFFF;
            return new Palette(0xFFFFFF, mid, dark, 0x20203A, 0x121224, mid);
        }
        float pulse = (float) (0.5 + 0.5 * Math.sin(2 * Math.PI * f / n));
        int mid = lerp(0x7A2BD0, 0xB060FF, pulse);
        return new Palette(lerp(0xFF9CFF, 0xFFFFFF, pulse), mid, 0x2A0A44, 0x141018, 0x0A080C, lerp(0xC080FF, 0xFFFFFF, pulse));
    }

    static int lerp(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    static void draw(BufferedImage img, int oy, String[] sp, Palette p, boolean tnt) {
        for (int y = 0; y < 16; y++) {
            String row = y < sp.length ? sp[y] : "";
            for (int x = 0; x < 16; x++) {
                char c = x < row.length() ? row.charAt(x) : '.';
                int col = switch (c) {
                    case 'L' -> p.light();
                    case 'M' -> p.mid();
                    case 'D' -> p.dark();
                    case 'h' -> p.handle();
                    case 'H' -> p.handleDark();
                    case 's' -> p.string();
                    case 'w' -> tnt ? 0xF2F2F2 : p.light();
                    default -> -1;
                };
                if (col >= 0) img.setRGB(x, oy + y, 0xFF000000 | col);
            }
        }
    }
}
