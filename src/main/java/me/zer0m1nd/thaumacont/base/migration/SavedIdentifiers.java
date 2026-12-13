package me.zer0m1nd.thaumacont.base.migration;

import com.google.gson.*;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.nbt.*;

/** Rewrites identifiers without converting numeric NBT types or replacing arbitrary player prose. */
final class SavedIdentifiers {
    private static final Pattern IDENTIFIER = Pattern.compile("[#a-zA-Z0-9_./:|=+@-]+");
    private static final Set<String> TEXT = Set.of("text", "Text", "title", "author", "Lore", "pages",
            "CustomName", "LastOutput", "messages", "filtered_messages", "LevelName", "Description",
            "Text1", "Text2", "Text3", "Text4", "filtered_pages", "filtered_title", "insertion");
    private SavedIdentifiers() {}

    static String key(String value) {
        if (value.indexOf(':') >= 0) return SeriesNamespaces.reference(value);
        return SeriesNamespaces.filename(value);
    }

    private static String value(String field, String text) {
        if ("Command".equals(field)) return SavedCommands.migrate(text);
        if ("translate".equals(field)) return SeriesNamespaces.languageKey(text);
        if ("ModId".equals(field) || "modid".equals(field) || "V".equals(field))
            return SeriesNamespaces.current(text).equals(text) ? SeriesNamespaces.reference(text) : SeriesNamespaces.current(text);
        if (text.startsWith("mod/")) return "mod/" + SeriesNamespaces.current(text.substring(4));
        if (text.startsWith("mod:")) return "mod:" + SeriesNamespaces.current(text.substring(4));
        if (text.startsWith("file/")) return text; // A player's ZIP or directory retains its own filename.
        if (text.indexOf(':') < 0 || text.contains("://")) return text;
        // A plain identifier or a research scan key.
        if (!IDENTIFIER.matcher(text).matches()) return text;
        return SeriesNamespaces.reference(text);
    }

    static JsonElement json(JsonElement input, String field) {
        if (input.isJsonObject()) {
            JsonObject out = new JsonObject();
            boolean changed = false;
            for (var e : input.getAsJsonObject().entrySet()) {
                String k = key(e.getKey());
                if (out.has(k)) throw new IllegalStateException("Conflicting JSON identifiers: " + e.getKey() + " / " + k);
                JsonElement v = json(e.getValue(), e.getKey());
                out.add(k, v);
                changed |= !k.equals(e.getKey()) || v != e.getValue();
            }
            return changed ? out : input;
        }
        if (input.isJsonArray()) {
            JsonArray out = new JsonArray();
            boolean changed = false;
            for (JsonElement v : input.getAsJsonArray()) {
                JsonElement next = json(v, field);
                out.add(next);
                changed |= next != v;
            }
            return changed ? out : input;
        }
        if (!input.isJsonPrimitive() || !input.getAsJsonPrimitive().isString() || TEXT.contains(field)) return input;
        String old = input.getAsString(), next = value(field, old);
        return old.equals(next) ? input : new JsonPrimitive(next);
    }

    static Tag nbt(Tag input, String field) {
        if (input instanceof CompoundTag tag) {
            CompoundTag result = null;
            for (String old : tag.getAllKeys()) {
                String next = key(old);
                Tag element = tag.get(old);
                // Only the two lists in Minecraft's DataPacks compound contain pack repository IDs.
                Tag updated = "DataPacks".equals(field) && ("Enabled".equals(old) || "Disabled".equals(old))
                        && element instanceof ListTag list && list.getElementType()==Tag.TAG_STRING
                        ? packList(list) : nbt(element, old);
                if (old.equals(next) && element == updated) continue;
                if (result == null) {
                    result = new CompoundTag();
                    for (String existing : tag.getAllKeys()) result.put(existing, tag.get(existing));
                }
                if (!old.equals(next)) {
                    if (result.contains(next)) throw new IllegalStateException("Conflicting NBT identifiers: " + old + " / " + next);
                    result.remove(old);
                }
                result.put(next, updated);
            }
            return result == null ? tag : result;
        }
        if (input instanceof ListTag list) {
            ListTag result = null;
            for (int i = 0; i < list.size(); i++) {
                Tag original = list.get(i), updated = nbt(original, field);
                if (original == updated) continue;
                if (result == null) {
                    result = new ListTag();
                    result.addAll(list);
                }
                result.set(i, updated);
            }
            return result == null ? list : result;
        }
        if (!(input instanceof StringTag string)) return input;
        String old = string.getAsString();
        if (TEXT.contains(field) || "Name".equals(field) && (old.startsWith("{") || old.startsWith("["))) {
            if ((!old.startsWith("{") && !old.startsWith("[")) || !old.contains("\"translate\"")) return input;
            try {
                JsonElement parsed = JsonParser.parseString(old), fixed = json(parsed, field);
                return fixed == parsed ? input : StringTag.valueOf(fixed.toString());
            } catch (JsonParseException ignored) { return input; }
        }
        String next = value(field, old);
        return old.equals(next) ? input : StringTag.valueOf(next);
    }

    private static ListTag packList(ListTag source) {
        ListTag out=null;
        for (int i=0;i<source.size();i++) {
            String before=source.getString(i), after=SeriesNamespaces.packId(before);
            if (before.equals(after)) continue;
            if (out==null) { out=new ListTag(); out.addAll(source); }
            out.set(i,StringTag.valueOf(after));
        }
        return out==null ? source : out;
    }
}
