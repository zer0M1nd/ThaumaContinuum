package me.zer0m1nd.thaumacont.base.client.background;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

/** Efros-Freeman image quilting. Select quiet substrate, cut overlapping patches along
 * minimum-error paths, and move the source's vignette to the expanded perimeter. */
public final class BackgroundQuilt {
    private BackgroundQuilt() {}

    public static BufferedImage expand(BufferedImage image, String resource) {
        int w = image.getWidth(), h = image.getHeight();
        boolean foreground = resource.endsWith("researchback.png") && resource.contains("concilium")
                || resource.endsWith("runecircle.png") || resource.endsWith("wgresearchbackawoken.png");
        int patch = Math.max(4, Math.min(112, Math.min(w, h) / (foreground ? 12 : 5)));
        if (w < patch || h < patch) throw new IllegalArgumentException("Background too small");
        int overlap = Math.max(2, patch / 2);
        int[] original = image.getRGB(0, 0, w, h, null, 0, w);
        int[] substrate = original.clone();
        double gain = removeVignette(substrate, w, h);
        int[] donors = donors(substrate, w, h, patch, foreground);
        int width = 2 * w, height = 2 * h;
        var output = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] canvas = ((java.awt.image.DataBufferInt) output.getRaster().getDataBuffer()).getData();
        var random = new Random(Arrays.hashCode(original));
        int[] usage = new int[donors.length];
        int[] error = new int[patch * patch], costs = new int[patch * overlap], back = new int[costs.length];
        int[] left = new int[patch], top = new int[patch];
        for (int y = 0; y < height - overlap; y += patch - overlap) {
            for (int x = 0; x < width - overlap; x += patch - overlap) {
                int pw = Math.min(patch, width - x), ph = Math.min(patch, height - y);
                int donor = select(canvas, width, x, y, substrate, w, donors, usage, pw, ph, overlap, random);
                for (int j = 0; j < ph; j++) for (int i = 0; i < pw; i++)
                    error[j * patch + i] = difference(canvas[(y + j) * width + x + i], substrate[donor + j * w + i]);
                if (x > 0) cut(error, patch, ph, overlap, false, costs, back, left);
                if (y > 0) cut(error, patch, pw, overlap, true, costs, back, top);
                for (int j = 0; j < ph; j++) for (int i = 0; i < pw; i++) {
                    int dst = (y + j) * width + x + i;
                    double mix = 1;
                    if (x > 0 && i < overlap) mix = smooth((i - left[j] + 3) / 6.0);
                    if (y > 0 && j < overlap) mix = Math.min(mix, smooth((j - top[i] + 3) / 6.0));
                    canvas[dst] = blend(canvas[dst], substrate[donor + j * w + i], mix);
                }
            }
        }
        if (!foreground) matchCloudLighting(canvas, width, height, substrate, w, h, patch);
        // Preserve the original composition and detail at native resolution. Blend only the rim.
        int ox = w / 2, oy = h / 2;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int idx = y * width + x, sx = x - ox, sy = y - oy;
            double outer = radius(x, y, width, height);
            if (sx >= 0 && sx < w && sy >= 0 && sy < h) {
                int src = sy * w + sx;
                double edge = Math.min(Math.min(sx, w - 1 - sx) / (double) w, Math.min(sy, h - 1 - sy) / (double) h);
                double feather;
                if (foreground) {
                    // Keep ink, runes and objects reaching the old border.
                    int neighbor = sy * w + Math.max(0, sx - 2);
                    double motif = smooth(difference(substrate[src], substrate[neighbor]) / 2400.0)
                            * smooth(difference(substrate[src], canvas[idx]) / 6500.0);
                    feather = Math.max(smooth(edge / .16), .8 * motif * smooth(edge / .065));
                } else {
                    double r = radius(sx, sy, w, h);
                    feather = smooth(edge / .14) * (1 - .75 * smooth((r - .62) / .64));
                }
                canvas[idx] = blend(canvas[idx], substrate[src], feather);
            }
            canvas[idx] = light(canvas[idx], 1 / (1 + gain * smooth((outer - .38) / .8)));
            if (sx >= 0 && sx < w && sy >= 0 && sy < h) {
                double center = 1 - smooth((radius(sx, sy, w, h) - .48) / .46);
                canvas[idx] = blend(canvas[idx], original[sy * w + sx], center);
            }
        }
        return output;
    }

    // Transfer only the low-frequency lighting. This keeps bright, asymmetric nebulae on
    // their original side of the page without pasting another star or geometric motif.
    private static void matchCloudLighting(int[] canvas, int width, int height, int[] source, int w, int h, int patch) {
        int stride = Math.max(3, patch / 6);
        var actual = new Lighting(canvas, width, height, stride);
        var target = new Lighting(source, w, h, stride);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int idx = y * width + x, p = canvas[idx];
            int from = actual.sample(x, y), to = target.sample(x / 2.0, y / 2.0);
            int corrected = p & 0xff000000;
            for (int s = 0; s < 24; s += 8) {
                int c = channel(p, s) + (int) Math.round(.8 * (channel(to, s) - channel(from, s)));
                corrected |= Math.max(0, Math.min(255, c)) << s;
            }
            canvas[idx] = corrected;
        }
    }

    private static final class Lighting {
        final int cols, rows, stride;
        final int[] samples;
        Lighting(int[] source, int w, int h, int stride) {
            this.stride = stride;
            cols = (w - 1) / stride + 1;
            rows = (h - 1) / stride + 1;
            samples = new int[cols * rows];
            for (int y = 0; y < rows; y++) for (int x = 0; x < cols; x++) {
                int r = 0, g = 0, b = 0, weights = 0;
                for (int dy = -5; dy <= 5; dy++) for (int dx = -5; dx <= 5; dx++) {
                    int sx = Math.max(0, Math.min(w - 1, (x + dx) * stride));
                    int sy = Math.max(0, Math.min(h - 1, (y + dy) * stride));
                    int color = source[sy * w + sx], weight = (6 - Math.abs(dx)) * (6 - Math.abs(dy));
                    r += channel(color, 16) * weight;
                    g += channel(color, 8) * weight;
                    b += channel(color, 0) * weight;
                    weights += weight;
                }
                samples[y * cols + x] = 0xff000000 | (r / weights) << 16 | (g / weights) << 8 | b / weights;
            }
        }
        int sample(double x, double y) {
            double u = x / stride, v = y / stride;
            int x0 = (int) u, y0 = (int) v, x1 = Math.min(cols-1, x0+1), y1 = Math.min(rows-1, y0+1);
            return blend(blend(samples[y0 * cols + x0], samples[y0 * cols + x1], u - x0),
                    blend(samples[y1 * cols + x0], samples[y1 * cols + x1], u - x0), v - y0);
        }
    }

    private static double removeVignette(int[] pixels, int w, int h) {
        double center = 0, edge = 0;
        int inner = 0, outer = 0;
        for (int y = 0; y < h; y += 3) for (int x = 0; x < w; x += 3) {
            int p = pixels[y * w + x];
            double luma = .299 * channel(p, 16) + .587 * channel(p, 8) + .114 * channel(p, 0);
            double r = radius(x, y, w, h);
            if (r < .5) { center += luma; inner++; }
            if (r > .9) { edge += luma; outer++; }
        }
        double gain = Math.min(1.6, Math.max(0, center / Math.max(1, inner) / (5 + edge / Math.max(1, outer)) - 1));
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            pixels[i] = light(pixels[i], 1 + gain * smooth((radius(x, y, w, h) - .38) / .8));
        }
        return gain;
    }

    private record Candidate(int offset, double salience) {}
    private static int[] donors(int[] source, int w, int h, int size, boolean foreground) {
        var pool = new ArrayList<Candidate>();
        int[] histogram = new int[4096];
        for (int p : source) histogram[(p >>> 12 & 0xf00) | (p >>> 8 & 0xf0) | (p >>> 4 & 0xf)]++;
        int mode = 0;
        for (int i = 1; i < histogram.length; i++) if (histogram[i] > histogram[mode]) mode = i;
        int substrateColor = (mode & 0xf00) << 12 | (mode & 0xf0) << 8 | (mode & 0xf) << 4 | 0x080808;
        int stride = Math.max(1, size / 3), sample = Math.max(1, size / 12);
        for (int y = 0; y <= h - size; y += stride) for (int x = 0; x <= w - size; x += stride) {
            double sum = 0, colorCost = 0;
            int peak = 0;
            for (int j = 1; j < size; j += sample) for (int i = 1; i < size; i += sample) {
                int p = (y + j) * w + x + i;
                int gradient = difference(source[p], source[p - 1]) + difference(source[p], source[p - w]);
                sum += gradient;
                if (foreground) colorCost += difference(source[p], substrateColor);
                peak = Math.max(peak, gradient);
            }
            double r = radius(x + size / 2, y + size / 2, w, h);
            pool.add(new Candidate(y * w + x, (sum + colorCost) * sample * sample / (size * size)
                    + (foreground ? .35 : .012) * peak + 300 * Math.max(0, .70 - r)));
        }
        pool.sort(Comparator.comparingDouble(Candidate::salience));
        int count = Math.min(pool.size(), Math.max(8, pool.size() / (foreground ? 48 : 3)));
        return pool.stream().limit(count).mapToInt(Candidate::offset).toArray();
    }

    private static int select(int[] canvas, int width, int x, int y, int[] source, int w, int[] donors,
                              int[] usage, int pw, int ph, int overlap, Random rng) {
        double best = Double.POSITIVE_INFINITY;
        int chosen = 0;
        for (int trial = 0; trial < 18; trial++) {
            int n = rng.nextInt(donors.length), donor = donors[n], count = 0;
            long sum = 0;
            int stride = Math.max(1, overlap / 4);
            for (int j = 0; j < ph; j += stride) {
                int end = y > 0 && j < overlap ? pw : x > 0 ? overlap : 0;
                for (int i = 0; i < end; i += stride) {
                    sum += difference(canvas[(y + j) * width + x + i], source[donor + j * w + i]);
                    count++;
                }
            }
            double score = sum / (double) Math.max(1, count) + 22 * usage[n] + rng.nextDouble() * 25;
            if (score < best) { best = score; chosen = n; }
        }
        usage[chosen]++;
        return donors[chosen];
    }

    private static void cut(int[] error, int stride, int length, int band, boolean transpose,
                            int[] cost, int[] back, int[] path) {
        for (int a = 0; a < length; a++) for (int b = 0; b < band; b++) {
            int idx = a * band + b, e = error[transpose ? b * stride + a : a * stride + b];
            if (a == 0) { cost[idx] = e; continue; }
            int prev = idx - band, best = prev;
            if (b > 0 && cost[prev - 1] < cost[best]) best = prev - 1;
            if (b + 1 < band && cost[prev + 1] < cost[best]) best = prev + 1;
            cost[idx] = e + cost[best];
            back[idx] = best % band;
        }
        int b = 0, row = (length - 1) * band;
        for (int i = 1; i < band; i++) if (cost[row + i] < cost[row + b]) b = i;
        for (int a = length - 1; a >= 0; a--) { path[a] = b; b = back[a * band + b]; }
    }

    private static double radius(int x, int y, int w, int h) { return Math.hypot((2.0 * x + 1) / w - 1, (2.0 * y + 1) / h - 1); }
    private static double smooth(double x) { x = Math.min(1, Math.max(0, x)); return x * x * (3 - 2 * x); }
    private static int channel(int pixel, int shift) { return pixel >>> shift & 255; }
    private static int difference(int a, int b) {
        int dr = channel(a, 16) - channel(b, 16), dg = channel(a, 8) - channel(b, 8), db = channel(a, 0) - channel(b, 0);
        return dr * dr + 2 * dg * dg + db * db;
    }
    private static int light(int p, double factor) {
        if (factor == 1) return p;
        int rgb = p & 0xff000000;
        for (int s = 0; s < 24; s += 8) rgb |= Math.min(255, (int) (channel(p, s) * factor + .5)) << s;
        return rgb;
    }
    private static int blend(int a, int b, double amount) {
        if (amount >= 1) return b;
        if (amount <= 0) return a;
        int out = 0;
        for (int s = 0; s < 32; s += 8) out |= (int) (channel(a, s) * (1 - amount) + channel(b, s) * amount + .5) << s;
        return out;
    }
}
