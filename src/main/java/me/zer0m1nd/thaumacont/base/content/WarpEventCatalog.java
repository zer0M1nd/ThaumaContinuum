package me.zer0m1nd.thaumacont.base.content;

import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import me.zer0m1nd.thaumacont.base.api.data.PackDataTable;
import me.zer0m1nd.thaumacont.base.api.research.WarpBehaviors;

/** Inclusive choice bands; higher priority wins, followed by the narrower range and stable ID. */
public final class WarpEventCatalog {
    public record Entry(String id, int low, int high, int priority, String behavior, JsonObject params,
                        String message, boolean enabled, Consumer<WarpBehaviors.Context> action) {
        public Entry { params = params.deepCopy(); }
        @Override public JsonObject params() { return params.deepCopy(); }
    }
    private static final String NONE = "thaumacontinuum:none";
    private static final Comparator<Entry> ORDER = Comparator.comparingInt(Entry::priority).reversed()
            .thenComparingLong(entry -> (long)entry.high() - entry.low()).thenComparing(Entry::id);
    private static final PackDataTable<Entry> TABLE;
    static {
        WarpEvents.registerBehaviors();
        TABLE = PackDataTable.register("warp_events", false, WarpEventCatalog::read).builtins("thaumacontinuum", "defaults");
    }

    private WarpEventCatalog() {}
    public static void initialize() { /* register the table before the first resource reload */ }
    public static Entry read(JsonObject row) {
        String id = row.get("id").getAsString();
        if (!id.contains(":")) throw new IllegalArgumentException("id requires a namespace: " + id);
        var key = ResourceLocation.parse(id);
        var range = row.getAsJsonArray("range");
        if (range == null || range.size() != 2) throw new IllegalArgumentException("range requires two inclusive integer bounds");
        int lo = range.get(0).getAsBigDecimal().intValueExact(), hi = range.get(1).getAsBigDecimal().intValueExact();
        if (lo > hi) throw new IllegalArgumentException("range minimum exceeds maximum");
        String behavior = row.get("behavior").getAsString();
        var params = row.has("params") ? row.getAsJsonObject("params") : new JsonObject();
        WarpEvents.validateParameters(behavior, params);
        return new Entry(id, lo, hi, row.has("priority") ? row.get("priority").getAsBigDecimal().intValueExact()
                : key.getNamespace().equals("thaumacontinuum") ? 0 : 1, behavior, params,
                row.has("message") ? row.get("message").getAsString() : "",
                !row.has("enabled") || row.get("enabled").getAsBoolean(), WarpBehaviors.require(behavior));
    }

    public static String choose(int choice) {
        return TABLE.server().values().stream().filter(e -> e.enabled() && e.low() <= choice && choice <= e.high())
                .min(ORDER).map(Entry::id).orElse(NONE);
    }
    public static boolean apply(ServerPlayer player, String id, int strength, boolean showPulse) {
        if (WarpLoginProtection.isWaiting(player)) return false;
        var event = new me.zer0m1nd.thaumacont.base.api.research.WarpEncounterEvent(player, ResourceLocation.parse(id), strength);
        if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return false;
        var resolved = TABLE.server().get(event.getEventId().toString());
        if (resolved != null && !resolved.enabled()) return false;
        if (resolved == null && !event.getEventId().toString().equals(NONE)) return false;
        if (showPulse) WarpEvents.visual(player, me.zer0m1nd.thaumacont.base.network.FocusEffectPacket.Kind.WARP_EVENT);
        if (resolved != null) {
            resolved.action().accept(new WarpBehaviors.Context(player, resolved.id(), strength, resolved.params()));
            if (!resolved.message().isEmpty()) WarpEvents.message(player, resolved.message());
        }
        return true;
    }
}
