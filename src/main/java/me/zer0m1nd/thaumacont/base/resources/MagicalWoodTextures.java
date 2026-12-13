package me.zer0m1nd.thaumacont.base.resources;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Builds the two wood sets from the player's original palette and installed texture templates. */
public final class MagicalWoodTextures {
    static final String OUTPUT = "assets/thaumacontinuum/textures/";
    private static final String ORIGINAL = "assets/thaumcraft/textures/blocks/";
    private static final List<String> VARIANTS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry");

    @FunctionalInterface
    public interface Templates {
        /** A missing optional variant has no stream. Paths are relative to textures/. */
        InputStream open(String namespace, String path) throws IOException;
    }

    private enum Part { PLANKS, BARK, INNER }
    private enum Surface { PLAIN, DOOR, BOARD, SIGN_ITEM, HANGING, DRAWER }

    private record Palette(List<Integer> planks, List<Integer> bark, List<Integer> inner) {
        List<Integer> get(Part part) {
            return switch (part) { case PLANKS -> planks; case BARK -> bark; case INNER -> inner; };
        }
    }

    private final Templates templates;
    private final Map<String, BufferedImage> images = new HashMap<>();
    private final Map<String, Palette> families = new HashMap<>();
    private final Map<String, byte[]> original;
    private final Map<String, byte[]> output;

    private MagicalWoodTextures(Map<String, byte[]> original, Templates templates, Map<String, byte[]> output) {
        this.original = original;
        this.templates = templates;
        this.output = output;
    }

    public static void generate(Map<String, byte[]> original, Templates templates, boolean drawers, Map<String, byte[]> output) throws IOException {
        var generator = new MagicalWoodTextures(original, templates, output);
        generator.wood("greatwood", "spruce", "dark_oak", "dark_oak", drawers);
        generator.wood("silverwood", "birch", "birch", "mangrove", drawers);
    }

    private void wood(String name, String stripped, String boards, String door, boolean drawers) throws IOException {
        boolean great = name.equals("greatwood");
        var top = original(name + "top");
        var planks = ramp(original("planks_" + name));
        var bark = ramp(original(name + "side"));
        var inner = great ? slice(ramp(top, false), .35, .95) : slice(planks, .4, .95);
        var palette = new Palette(planks, great ? bark : slice(bark, .12, 1), inner);
        var highlights = great ? slice(inner, 0, .7) : List.<Integer>of();
        var side = recolor(name, stripped, "block/stripped_%s_log", Surface.PLAIN, Part.INNER, palette, highlights, false);
        var strippedTop = new BufferedImage(top.getWidth(), top.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var edge = ramp(top, true);
        var sideColors = ramp(side);
        for (int y = 0; y < top.getHeight(); y++) for (int x = 0; x < top.getWidth(); x++) {
            int pixel = top.getRGB(x, y);
            strippedTop.setRGB(x, y, border(top, x, y) ? quantile(edge, sideColors, light(pixel)) : pixel);
        }
        write("block/stripped_" + name + "_log_top", strippedTop);
        for (var path : List.of("block/%s_door_top", "block/%s_door_bottom", "block/%s_trapdoor", "item/%s_door"))
            recolor(name, door, path, Surface.DOOR, Part.PLANKS, palette, highlights, false);
        recolor(name, boards, "entity/signs/%s", Surface.BOARD, Part.PLANKS, palette, highlights, false);
        recolor(name, boards, "item/%s_sign", Surface.SIGN_ITEM, Part.PLANKS, palette, highlights, true);
        for (var path : List.of("entity/signs/hanging/%s", "gui/hanging_signs/%s", "item/%s_hanging_sign"))
            recolor(name, stripped, path, Surface.HANGING, Part.INNER, palette, highlights, true);
        for (var path : List.of("entity/boat/%s", "entity/chest_boat/%s", "item/%s_boat", "item/%s_chest_boat"))
            recolor(name, boards, path, Surface.PLAIN, Part.PLANKS, palette, highlights, true);
        if (drawers) for (var face : List.of("front_1", "front_2", "front_4", "side"))
            recolor(name, boards, "block/%s_" + face, Surface.DRAWER, Part.PLANKS, palette, highlights, true);
    }

    private BufferedImage recolor(String name, String wood, String pattern, Surface surface, Part primary,
                                  Palette target, List<Integer> highlights, boolean keepShared) throws IOException {
        String namespace = surface == Surface.DRAWER ? "functionalstorage" : "minecraft";
        var image = require(namespace, pattern.formatted(wood));
        var reference = vanilla(wood);
        var variants = new ArrayList<BufferedImage>();
        if (keepShared) for (var kind : VARIANTS) {
            var variant = template(namespace, pattern.formatted(kind));
            if (variant != null) variants.add(variant);
        }
        var result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var tones = new HashMap<Long, Integer>();
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int color = image.getRGB(x, y);
            if ((color >>> 24) == 0) {
                result.setRGB(x, y, color);
                continue;
            }
            if (shared(variants, x, y, color) || hardware(surface, color, reference.get(primary))) {
                result.setRGB(x, y, color);
                continue;
            }
            Part part = switch (surface) {
                case BOARD -> y >= 14 && x < 8 ? Part.BARK : Part.PLANKS;
                case SIGN_ITEM -> y >= 11 ? Part.BARK : Part.PLANKS;
                case DRAWER -> distance(color, reference.bark) < distance(color, reference.planks) ? Part.BARK : Part.PLANKS;
                default -> primary;
            };
            long key = (long) part.ordinal() << 32 | Integer.toUnsignedLong(color);
            int mapped = tones.computeIfAbsent(key, ignored -> tone(color, reference.get(part), target.get(part),
                    part == Part.INNER ? List.of() : highlights));
            result.setRGB(x, y, mapped);
        }
        String path = pattern.formatted(name);
        write(surface == Surface.DRAWER ? "block/compat/functionalstorage/" + path.substring("block/".length()) : path, result);
        return result;
    }

    private static boolean hardware(Surface surface, int color, List<Integer> reference) {
        if (surface != Surface.DOOR && surface != Surface.HANGING) return false;
        int r = red(color), g = green(color), b = blue(color);
        if (surface == Surface.DOOR && r >= 140 && b <= .4 * r) return true;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 10 && distance(color, reference) > 30 * 30;
    }

    private static boolean shared(List<BufferedImage> variants, int x, int y, int pixel) {
        if (variants.size() < 2) return false;
        for (var variant : variants)
            if (variant.getWidth() != variants.get(0).getWidth() || x >= variant.getWidth() || y >= variant.getHeight()
                    || variant.getRGB(x, y) != pixel) return false;
        return true;
    }

    private Palette vanilla(String wood) throws IOException {
        var palette = families.get(wood);
        if (palette == null) {
            palette = new Palette(ramp(require("minecraft", "block/" + wood + "_planks")),
                    ramp(require("minecraft", "block/" + wood + "_log")),
                    ramp(require("minecraft", "block/stripped_" + wood + "_log")));
            families.put(wood, palette);
        }
        return palette;
    }

    private BufferedImage original(String path) throws IOException {
        var bytes = original.get(ORIGINAL + path + ".png");
        if (bytes == null) throw new IOException("Missing original wood palette " + path);
        return decode(new ByteArrayInputStream(bytes), path);
    }

    private BufferedImage template(String namespace, String path) throws IOException {
        String key = namespace + ":" + path;
        if (!images.containsKey(key)) {
            try (var stream = templates.open(namespace, path + ".png")) {
                images.put(key, stream == null ? null : decode(stream, key));
            }
        }
        return images.get(key);
    }

    private BufferedImage require(String namespace, String path) throws IOException {
        var image = template(namespace, path);
        if (image == null) throw new IOException("Missing wood texture template " + namespace + ":" + path);
        return image;
    }

    private static BufferedImage decode(InputStream stream, String name) throws IOException {
        var image = ImageIO.read(stream);
        if (image == null) throw new IOException("Invalid wood texture " + name);
        return image;
    }

    private void write(String path, BufferedImage image) throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        output.put(OUTPUT + path + ".png", bytes.toByteArray());
    }

    private static boolean border(BufferedImage img, int x, int y) {
        return x == 0 || y == 0 || x == img.getWidth() - 1 || y == img.getHeight() - 1;
    }

    private static List<Integer> ramp(BufferedImage img) { return ramp(img, null); }

    private static List<Integer> ramp(BufferedImage img, Boolean edge) {
        var colors = new ArrayList<Integer>();
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
            int c = img.getRGB(x, y);
            if ((c >>> 24) != 0 && (edge == null || border(img, x, y) == edge)) colors.add(c);
        }
        colors.sort(Comparator.comparingDouble(MagicalWoodTextures::light));
        return colors;
    }

    private static List<Integer> slice(List<Integer> colors, double low, double high) {
        int last = colors.size() - 1;
        return colors.subList((int)(low * last), (int)(high * last) + 1);
    }

    private static int quantile(List<Integer> from, List<Integer> to, double value) {
        int low = 0, high = from.size() - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (light(from.get(mid)) < value) low = mid + 1;
            else high = mid;
        }
        double rank = (double)low / Math.max(1, from.size() - 1);
        return to.get((int)Math.round(rank * (to.size() - 1)));
    }

    private static int tone(int color, List<Integer> from, List<Integer> to, List<Integer> highlights) {
        double value = light(color), min = light(from.get(0)), max = light(from.get(from.size() - 1));
        int low = to.get(0), high = to.get(to.size() - 1), rgb;
        if (value < min) {
            rgb = scaled(low, light(low) * value / Math.max(1, min));
        } else if (value > max) {
            double overflow = (value - max) / Math.max(1, 255 - max);
            rgb = scaled(high, light(high) + overflow * (255 - light(high)));
            if (!highlights.isEmpty()) {
                double weight = Math.min(1, (value - max) / 60);
                int chip = highlights.get((int)Math.round(Math.min(1, overflow * 1.6) * (highlights.size() - 1)));
                rgb = rgb(red(rgb) * (1 - weight) + red(chip) * weight,
                        green(rgb) * (1 - weight) + green(chip) * weight, blue(rgb) * (1 - weight) + blue(chip) * weight);
            }
        } else rgb = quantile(from, to, value);
        return color & 0xff000000 | rgb & 0xffffff;
    }

    private static int scaled(int color, double luminance) {
        double scale = luminance / Math.max(1, light(color));
        return rgb(red(color) * scale, green(color) * scale, blue(color) * scale);
    }

    private static int distance(int color, List<Integer> palette) {
        int best = Integer.MAX_VALUE;
        for (int p : palette) {
            int r = red(color) - red(p), g = green(color) - green(p), b = blue(color) - blue(p);
            best = Math.min(best, r*r + g*g + b*b);
        }
        return best;
    }

    private static int rgb(double r, double g, double b) { return byteValue(r) << 16 | byteValue(g) << 8 | byteValue(b); }
    private static int byteValue(double value) { return (int)Math.max(0, Math.min(255, Math.round(value))); }
    private static int red(int c) { return c >> 16 & 255; }
    private static int green(int c) { return c >> 8 & 255; }
    private static int blue(int c) { return c & 255; }
    private static double light(int c) { return .299 * red(c) + .587 * green(c) + .114 * blue(c); }
}
