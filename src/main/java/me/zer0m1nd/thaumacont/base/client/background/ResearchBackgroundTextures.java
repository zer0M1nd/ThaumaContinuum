package me.zer0m1nd.thaumacont.base.client.background;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Owned by the render thread, except for decoding and quilting a single image at a time. */
public final class ResearchBackgroundTextures {
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        var thread = new Thread(r, "Thauma Continuum book background");
        thread.setDaemon(true);
        return thread;
    });
    private record Entry(ResourceLocation texture, int bytes) {}
    private static final LinkedHashMap<ResourceLocation, Entry> textures = new LinkedHashMap<>(8, .75f, true);
    private static final HashSet<ResourceLocation> unavailable = new HashSet<>();
    private static int bytes, generation;
    private static boolean busy;
    private static ResourceLocation wanted;

    private ResearchBackgroundTextures() {}

    public static ResourceLocation lookup(ResourceLocation original) {
        wanted = original;
        Entry cached = textures.get(original);
        if (cached != null) return cached.texture();
        if (busy || unavailable.contains(original)) return null;
        var mc = Minecraft.getInstance();
        var resources = mc.getResourceManager();
        int epoch = generation, maxSide = RenderSystem.maxSupportedTextureSize();
        busy = true;
        WORKER.execute(() -> {
            NativeImage image = null;
            try {
                image = load(resources, original, maxSide);
            } catch (RuntimeException | IOException e) {
                LogUtils.getLogger().debug("Could not expand research background {}", original, e);
            } finally {
                NativeImage ready = image;
                mc.execute(() -> install(original, epoch, ready));
            }
        });
        return null;
    }

    private static NativeImage load(ResourceManager resources, ResourceLocation source, int maxSide) throws IOException {
        try (var input = resources.open(source); var stream = new MemoryCacheImageInputStream(input)) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 4 || h < 4 || w > maxSide / 2 || h > maxSide / 2 || (long) w * h > MAX_BYTES / 16) return null;
                var quilt = BackgroundQuilt.expand(reader.read(0), source.toString());
                var out = new NativeImage(quilt.getWidth(), quilt.getHeight(), false);
                try {
                    int[] pixels = ((java.awt.image.DataBufferInt) quilt.getRaster().getDataBuffer()).getData();
                    for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
                        int p = pixels[y * out.getWidth() + x];
                        out.setPixelRGBA(x, y, p & 0xff00ff00 | (p >>> 16 & 255) | (p & 255) << 16);
                    }
                    return out;
                } catch (Throwable e) {
                    out.close();
                    throw e;
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static void install(ResourceLocation source, int epoch, NativeImage image) {
        busy = false;
        if (epoch != generation || !source.equals(wanted)) {
            if (image != null) image.close();
            return;
        }
        if (image == null) { unavailable.add(source); return; }
        var manager = Minecraft.getInstance().getTextureManager();
        int size = image.getWidth() * image.getHeight() * 4;
        var it = textures.values().iterator();
        while (textures.size() >= 4 || bytes + size > MAX_BYTES) {
            var oldest = it.next();
            manager.release(oldest.texture());
            bytes -= oldest.bytes();
            it.remove();
        }
        var texture = new DynamicTexture(image);
        try {
            var id = manager.register("thaumacontinuum_book_background", texture);
            textures.put(source, new Entry(id, size));
            bytes += size;
        } catch (RuntimeException e) {
            texture.close();
            unavailable.add(source);
            LogUtils.getLogger().warn("Could not upload research background {}", source, e);
        }
    }

    public static void idle() {
        wanted = null;
        if (textures.isEmpty()) return;
        var manager = Minecraft.getInstance().getTextureManager();
        textures.values().forEach(entry -> manager.release(entry.texture()));
        textures.clear();
        bytes = 0;
    }

    public static void reload(ResourceManager resources) {
        generation++;
        unavailable.clear();
        idle();
    }
}
