package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import dev.latvian.mods.kubejs.util.JsonIO;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import me.zer0m1nd.thaumacont.base.api.research.WarpBehaviors;

public final class WarpScriptData extends EventJS {
    private final JsonArray entries = new JsonArray();
    private final Map<String, Consumer<WarpBehaviors.Context>> behaviors = new LinkedHashMap<>();

    public Row create(String id) { return new Row(entry(id)); }
    public void remove(String id) { entry(id).addProperty("remove", true); }
    public void modify(String id, Object fields) {
        var row = entry(id);
        JsonIO.of(fields).getAsJsonObject().entrySet().forEach(e -> {
            if (!e.getKey().equals("id") && !e.getKey().equals("remove")) row.add(e.getKey(), e.getValue().deepCopy());
        });
        row.addProperty("patch", true);
    }
    private JsonObject entry(String raw) {
        var id = ResourceLocation.parse(raw.contains(":") ? raw : "thaumacontinuum:" + raw);
        var row = new JsonObject();
        row.addProperty("id", id.toString()); entries.add(row);
        return row;
    }
    public final class Row {
        private final JsonObject row;
        Row(JsonObject row) { this.row = row; }
        public Row range(int low, int high) {
            if (low > high) throw new IllegalArgumentException("range minimum exceeds maximum");
            var values = new JsonArray(); values.add(low); values.add(high); row.add("range", values); return this;
        }
        public Row behaviorId(String id) { row.addProperty("behavior", ResourceLocation.parse(id).toString()); return this; }
        public Row behavior(Consumer<BehaviorContext> callback) {
            String id = "kubejs:thaumacontinuum_warp/" + row.get("id").getAsString().replace(':', '/');
            behaviors.put(id, context -> {
                try { callback.accept(new BehaviorContext(context)); }
                catch (RuntimeException ex) { ScriptType.SERVER.console.error("Warp behavior " + context.id(), ex); }
            });
            return behaviorId(id);
        }
        public Row params(Object params) { row.add("params", JsonIO.of(params).getAsJsonObject()); return this; }
        public Row message(String key) { row.addProperty("message", key); return this; }
        public Row priority(int value) { row.addProperty("priority", value); return this; }
        public Row enabled(boolean value) { row.addProperty("enabled", value); return this; }
    }
    public static final class BehaviorContext {
        public final net.minecraft.server.level.ServerPlayer player;
        public final String id;
        public final int strength;
        public final JsonObject params;
        BehaviorContext(WarpBehaviors.Context context) {
            player = context.player(); id = context.id(); strength = context.strength(); params = context.params();
        }
    }
    void publish(DataPackEventJS pack) {
        WarpBehaviors.replaceScriptBehaviors(behaviors);
        if (entries.isEmpty()) return;
        var doc = new JsonObject(); doc.addProperty("format", 1); doc.add("entries", entries);
        pack.addJson(ResourceLocation.parse("kubejs:warp_events/thaumacontinuum_scripts"), doc);
    }
}
