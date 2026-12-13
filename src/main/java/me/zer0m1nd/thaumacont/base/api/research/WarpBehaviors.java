package me.zer0m1nd.thaumacont.base.api.research;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Server-side actions referenced by warp_events data. Each decoded row retains its behavior. */
public final class WarpBehaviors {
    public record Context(ServerPlayer player, String id, int strength, JsonObject params) {
        public Context { params = params.deepCopy(); }
        @Override public JsonObject params() { return params.deepCopy(); }
    }

    private static final Map<String, Consumer<Context>> REGISTERED = new HashMap<>();
    private static Map<String, Consumer<Context>> scripts = Map.of();
    private WarpBehaviors() {}

    public static synchronized void register(String id, Consumer<Context> behavior) {
        if (!id.contains(":") || ResourceLocation.tryParse(id) == null) throw new IllegalArgumentException("Invalid behavior id: " + id);
        if (REGISTERED.putIfAbsent(id, Objects.requireNonNull(behavior)) != null)
            throw new IllegalArgumentException("Duplicate warp behavior: " + id);
    }

    public static synchronized void replaceScriptBehaviors(Map<String, Consumer<Context>> handlers) {
        for (String id : handlers.keySet()) if (REGISTERED.containsKey(id))
            throw new IllegalArgumentException("Script shadows registered warp behavior: " + id);
        scripts = Map.copyOf(handlers);
    }

    public static synchronized Consumer<Context> require(String id) {
        var behavior = REGISTERED.getOrDefault(id, scripts.get(id));
        if (behavior == null) throw new IllegalArgumentException("Unknown behavior: " + id);
        return behavior;
    }
}
