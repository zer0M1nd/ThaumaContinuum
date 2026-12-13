package me.zer0m1nd.thaumacont.base.api.worldgen;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntUnaryOperator;
import net.minecraft.resources.ResourceLocation;

/** Changes a configured TerraBlender region weight at world start. */
public final class RegionWeights {
    private record Entry(ResourceLocation id, int priority, ResourceLocation region, IntUnaryOperator transform) {}
    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

    public static synchronized void register(ResourceLocation id, int priority, ResourceLocation region, IntUnaryOperator transform) {
        if (ENTRIES.stream().anyMatch(e -> e.id.equals(id))) throw new IllegalArgumentException("Duplicate region weight " + id);
        ENTRIES.add(new Entry(id, priority, region, transform));
        ENTRIES.sort(Comparator.comparingInt(Entry::priority).thenComparing(Entry::id));
    }

    public static int apply(ResourceLocation region, int configured) {
        int value = configured;
        for (var entry : ENTRIES) if (entry.region.equals(region)) value = entry.transform.applyAsInt(value);
        return Math.max(0, Math.min(10000, value));
    }
    private RegionWeights() {}
}
