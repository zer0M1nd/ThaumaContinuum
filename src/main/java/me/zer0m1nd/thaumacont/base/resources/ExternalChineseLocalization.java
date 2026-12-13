package me.zer0m1nd.thaumacont.base.resources;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.locale.Language;
import me.zer0m1nd.thaumacont.base.research.ChineseBookTypography;

/**
 * Tracks translation keys whose final active value came from external legacy
 * archives or Chinese fallback packs rather than this mod series' own resources.
 */
public final class ExternalChineseLocalization {
    private static final ThreadLocal<Map<String, Set<String>>> BUILDING = new ThreadLocal<>();
    private static final Map<Language, Map<String, Set<String>>> BY_LANGUAGE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile Map<String, Set<String>> latest = Map.of();

    private ExternalChineseLocalization() {}

    public static boolean isExternalPack(String packId) {
        if (packId == null || packId.isEmpty()) return false;
        return packId.equals(ExternalResourceLoading.PACK_ID)
                || packId.startsWith(ExternalResourceLoading.PACK_ID + "/")
                || packId.equals(LegacyLocalization.PACK_ID)
                || packId.equals(LegacyOfficialTranslations.PACK_ID);
    }

    public static void beginLoad() {
        BUILDING.set(new HashMap<>());
    }

    public static void markExternal(String language, String key) {
        if (!ChineseBookTypography.chinese(language)) return;
        var map = BUILDING.get();
        if (map != null) map.computeIfAbsent(language, ignored -> new HashSet<>()).add(key);
    }

    public static void markNative(String language, String key) {
        if (!ChineseBookTypography.chinese(language)) return;
        var map = BUILDING.get();
        if (map != null) {
            var set = map.get(language);
            if (set != null) set.remove(key);
        }
    }

    public static void commit(Language language) {
        var built = BUILDING.get();
        BUILDING.remove();
        if (built == null) return;
        var frozen = new HashMap<String, Set<String>>();
        built.forEach((locale, keys) -> {
            if (!keys.isEmpty()) frozen.put(locale, Set.copyOf(keys));
        });
        var immutable = Map.copyOf(frozen);
        latest = immutable;
        if (language != null) BY_LANGUAGE.put(language, immutable);
    }

    public static boolean isExternal(String locale, String key) {
        if (key == null || key.isEmpty() || !ChineseBookTypography.chinese(locale)) return false;
        var active = Language.getInstance();
        Map<String, Set<String>> table = active != null ? BY_LANGUAGE.get(active) : null;
        if (table == null) table = latest;
        var keys = table.get(locale);
        return keys != null && keys.contains(key);
    }

    /** Test helper to bind explicit external keys to the current Language instance. */
    public static void setForTesting(Language language, String locale, Set<String> keys) {
        var map = keys.isEmpty() ? Map.<String, Set<String>>of() : Map.of(locale, Set.copyOf(keys));
        latest = map;
        if (language != null) BY_LANGUAGE.put(language, map);
    }
}
