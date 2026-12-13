package me.zer0m1nd.thaumacont.base.migration;

import net.minecraft.resources.ResourceLocation;

/** Old references resolve to one registered key. Only physical lookups inside an old pack require its raw path. */
public final class LegacyLocations {
    private static final ThreadLocal<Boolean> READING_OLD_PACK = new ThreadLocal<>();
    private LegacyLocations() {}

    public static String namespace(String namespace) {
        String current = SeriesNamespaces.current(namespace);
        return current.equals(namespace) || READING_OLD_PACK.get() == null ? current : namespace;
    }

    static ResourceLocation archivePath(String namespace, String path) {
        Boolean previous = READING_OLD_PACK.get();
        READING_OLD_PACK.set(true);
        try {
            return new ResourceLocation(namespace, path);
        } finally {
            if (previous == null) READING_OLD_PACK.remove();
            else READING_OLD_PACK.set(previous);
        }
    }
}
