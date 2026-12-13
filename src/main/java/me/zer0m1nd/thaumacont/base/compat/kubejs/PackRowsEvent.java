package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import dev.latvian.mods.kubejs.util.JsonIO;
import net.minecraft.resources.ResourceLocation;

/** A pack author's ordered edits to one reloadable table. One event instance belongs to one reload. */
public class PackRowsEvent extends EventJS {
    protected final JsonArray entries = new JsonArray();
    private final JsonArray scriptLines = new JsonArray();

    public static String scriptLocation() {
        var context = dev.latvian.mods.kubejs.script.ScriptManager.getCurrentContext();
        if (context == null) return null;
        int[] line = new int[1];
        String path = dev.latvian.mods.rhino.Context.getSourcePositionFromStack(context, line);
        return path == null ? null : path + "#" + line[0];
    }
    public static class Row {
        protected final JsonObject data;
        public Row(JsonObject data) { this.data = data; }
        public Row set(String field, Object value) {
            if ("id".equals(field) || "remove".equals(field) || "patch".equals(field))
                throw new IllegalArgumentException("Use create, modify or remove for " + field);
            data.add(field, JsonIO.of(value));
            return this;
        }
        public Row research(String key) { return set("research", key); }
        public Row icon(String texture) { return set("icon", texture); }
        public Row behavior(String id) { return set("behavior", id); }
        public Row enabled(boolean enabled) { return set("enabled", enabled); }
        public Row params(Object params) { return set("params", params); }
    }
    protected JsonObject row(String id) {
        if (id.isBlank() || id.length() > 256) throw new IllegalArgumentException("Invalid entry id " + id);
        var data = new JsonObject();
        data.addProperty("id", id);
        entries.add(data);
        scriptLines.add(scriptLocation());
        return data;
    }
    public Row create(String id, JsonObject fields) {
        return fill(new Row(row(id)), fields);
    }
    public Row modify(String id, JsonObject fields) {
        var data = row(id);
        data.addProperty("patch", true);
        return fill(new Row(data), fields);
    }
    private static Row fill(Row row, JsonObject fields) {
        fields.entrySet().forEach(field -> row.set(field.getKey(), field.getValue()));
        return row;
    }
    public void remove(String id) { row(id).addProperty("remove", true); }
    public void publish(EventHandler handler, DataPackEventJS pack, String directory) {
        if (!handler.hasListeners()) return;
        handler.post(ScriptType.SERVER, this);
        if (entries.isEmpty()) return;
        var document = new JsonObject();
        document.addProperty("format", 1);
        document.add("entries", entries);
        document.add("script_lines", scriptLines);
        pack.addJson(new ResourceLocation("kubejs", directory + "/script.json"), document);
    }
    /** Only invoked by logical-server callers. One failed script does not interrupt unrelated effects. */
    public static boolean invoke(String behavior, Runnable callback) {
        try { callback.run(); return true; }
        catch (RuntimeException error) { ScriptType.SERVER.console.error("Thauma Continuum behavior " + behavior, error); return false; }
    }
}
