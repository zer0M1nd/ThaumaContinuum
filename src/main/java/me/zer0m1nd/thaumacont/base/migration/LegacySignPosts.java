package me.zer0m1nd.thaumacont.base.migration;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.MissingMappingsEvent;

/** Supplementaries includes the wood owner's namespace in the path of its generated items and recipes. */
public final class LegacySignPosts {
    private static final String SUPPLEMENTARIES = "supplementaries";
    private static final ResourceLocation ITEMS = new ResourceLocation("minecraft", "item");
    private static final Map<ResourceLocation, ResourceLocation> MOVED = moved();

    private LegacySignPosts() {}

    private static Map<ResourceLocation, ResourceLocation> moved() {
        Map<ResourceLocation, ResourceLocation> ids = new HashMap<>();
        add(ids, "thaumacontinuum", "greatwood");
        add(ids, "thaumacontinuum", "silverwood");
        add(ids, "thaumacont_forbidden", "taint");
        add(ids, "thaumacont_tainted", "warpwood");
        add(ids, "thaumacont_bases", "ender");
        return Map.copyOf(ids);
    }

    private static void add(Map<ResourceLocation, ResourceLocation> ids, String owner, String wood) {
        String suffix = "/sign_post_" + wood;
        ids.put(new ResourceLocation(SUPPLEMENTARIES, SeriesNamespaces.former(owner) + suffix),
                new ResourceLocation(SUPPLEMENTARIES, owner + suffix));
    }

    public static ResourceLocation replacement(ResourceLocation id) {
        return id == null ? null : MOVED.get(id);
    }

    /** Called after dynamic item registration, while Forge can still accept aliases. */
    public static void addItemAliases(ForgeRegistry<?> registry) {
        if (!ITEMS.equals(registry.getRegistryName()) || registry.isLocked()) return;
        MOVED.forEach((oldId, newId) -> {
            if (!registry.containsKey(oldId) && registry.containsKey(newId)) registry.addAlias(oldId, newId);
        });
    }

    public static void remapMissingItems(MissingMappingsEvent event) {
        for (var mapping : event.getMappings(Registries.ITEM, SUPPLEMENTARIES)) {
            ResourceLocation target = replacement(mapping.getKey());
            if (target != null && ForgeRegistries.ITEMS.containsKey(target))
                mapping.remap(ForgeRegistries.ITEMS.getValue(target));
        }
    }

    /** Forge's holder, delegate and numeric ID lookups do not consult its value aliases. */
    public static <T> T findReference(ResourceLocation registryName, Map<?, T> entries, Object key) {
        T exact = entries.get(key);
        if (exact != null || !ITEMS.equals(registryName) || !(key instanceof ResourceLocation id)) return exact;
        ResourceLocation target = replacement(id);
        return target == null ? null : entries.get(target);
    }
}
