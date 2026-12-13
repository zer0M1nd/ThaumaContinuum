package me.zer0m1nd.thaumacont.base.api.worldgen;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;

/** Per-tree boundaries inside a compound feature. Callbacks execute on the generating thread. */
public final class GenerationScopes {
    public interface Listener {
        void begin(WorldGenLevel level, BlockPos origin, ResourceLocation feature);
        void end(boolean placed);
    }
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    public static void addListener(Listener listener) { LISTENERS.addIfAbsent(listener); }
    public static boolean place(WorldGenLevel level, BlockPos origin, ResourceLocation feature, BooleanSupplier body) {
        if (LISTENERS.isEmpty()) return body.getAsBoolean();
        var snapshot = LISTENERS.toArray(Listener[]::new);
        boolean placed = false;
        int entered = 0;
        try {
            for (var listener : snapshot) { listener.begin(level, origin, feature); entered++; }
            placed = body.getAsBoolean();
            return placed;
        } finally {
            while (entered > 0) snapshot[--entered].end(placed);
        }
    }
    private GenerationScopes() {}
}
