package me.zer0m1nd.thaumacont.base.api.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

/** Startup extensions must register during mod construction, before the registry events. */
public final class StartupDefinitionSources {
    public interface Source {
        String owner();
        JsonArray rows(String kind);
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<String, String> KEYS = new TreeMap<>(Map.of(
            "aspects", "tag", "wand_rods", "tag", "wand_caps", "tag", "focus_upgrades", "key"));
    private static final Map<String, JsonArray> SNAPSHOTS = new TreeMap<>();
    private static final Map<String, Map<String, java.util.function.BiPredicate<JsonObject,JsonArray>>> SCRIPT_CHECKS = new TreeMap<>();
    private static final Map<String, Supplier<JsonArray>> FINGERPRINTS = new TreeMap<>();
    private static boolean sealed;

    private StartupDefinitionSources() {}

    public static synchronized void register(Source source) {
        if (sealed) throw new IllegalStateException("Startup definitions have already been collected");
        String owner = source.owner();
        if (!ResourceLocation.isValidNamespace(owner) || owner.equals("minecraft") || owner.equals("thaumacontinuum"))
            throw new IllegalArgumentException("Invalid startup source namespace: " + owner);
        SOURCES.add(source);
    }

    /** Additional registries use id by default. Declare a different key before reading their rows. */
    public static synchronized void registerKind(String kind, String idField) {
        if (SNAPSHOTS.containsKey(kind)) throw new IllegalStateException("Already read " + kind);
        var existing = KEYS.putIfAbsent(kind, Objects.requireNonNull(idField));
        if (existing != null && !existing.equals(idField)) throw new IllegalArgumentException("Conflicting ID field for " + kind);
    }

    /** Script authors can own several new namespaces, never an installed mod's namespace. */
    public static synchronized void registerScriptRows(String kind, JsonArray rows) {
        registerScriptRows(kind, rows, null);
    }

    /** Validate script-owned rows against the complete normalized registry after all mod constructors finish. */
    public static synchronized void registerScriptRows(String kind, JsonArray rows,
            java.util.function.BiPredicate<JsonObject,JsonArray> check) {
        var groups = new TreeMap<String, JsonArray>();
        String field = KEYS.getOrDefault(kind, "id");
        for (var element : rows) {
            var row = element.getAsJsonObject();
            var id = ResourceLocation.parse(row.get(field).getAsString());
            if (id.getNamespace().equals("minecraft") || id.getNamespace().equals("thaumacontinuum")
                    || ModList.get().getMods().stream().anyMatch(mod -> mod.getModId().equals(id.getNamespace())))
                throw new IllegalArgumentException("Script definitions need a new pack namespace: " + id);
            groups.computeIfAbsent(id.getNamespace(), ignored -> new JsonArray()).add(row.deepCopy());
        }
        groups.forEach((owner, sourceRows) -> register(new Source() {
            public String owner() { return owner; }
            public JsonArray rows(String requested) { return requested.equals(kind) ? sourceRows : new JsonArray(); }
        }));
        if (check != null) {
            var checks = SCRIPT_CHECKS.computeIfAbsent(kind, ignored -> new TreeMap<>());
            for (var row : rows) checks.put(row.getAsJsonObject().get(field).getAsString(), check);
        }
    }

    public static synchronized JsonArray checked(String kind, JsonArray normalized) {
        var checks = SCRIPT_CHECKS.get(kind);
        if (checks == null || checks.isEmpty()) return normalized;
        String field = KEYS.getOrDefault(kind, "id");
        var result = new JsonArray();
        for (var element : normalized) {
            var row = element.getAsJsonObject();
            var check = checks.get(row.get(field).getAsString());
            if (check == null || check.test(row, normalized)) result.add(row);
        }
        return result;
    }

    /** Returns detached rows in stable ID order, retaining the same entries for the complete session. */
    public static synchronized JsonArray rows(String kind) {
        sealed = true;
        return SNAPSHOTS.computeIfAbsent(kind, StartupDefinitionSources::collect).deepCopy();
    }

    private static JsonArray collect(String kind) {
        String field = KEYS.getOrDefault(kind, "id");
        var rows = new ArrayList<JsonObject>();
        var ids = new HashSet<String>();
        for (var source : SOURCES) {
            for (var element : source.rows(kind)) {
                var row = element.getAsJsonObject();
                String id = row.get(field).getAsString();
                if (!id.contains(":") || !ResourceLocation.parse(id).getNamespace().equals(source.owner()))
                    throw new IllegalArgumentException("Startup definition " + id + " must belong to " + source.owner());
                if (!ids.add(id) && !kind.equals("aspects")) throw new IllegalArgumentException("Duplicate " + kind + " definition " + id);
                if (kind.equals("focus_upgrades") && row.has("id"))
                    throw new IllegalArgumentException("Numeric focus IDs are reserved for bundled upgrades: " + id);
                rows.add(row.deepCopy());
            }
        }
        rows.sort(Comparator.comparing(row -> row.get(field).getAsString()));
        var array = new JsonArray();
        rows.forEach(array::add);
        return array;
    }

    /** Include complete additional registries (defaults and script rows) in the login handshake. */
    public static synchronized void includeInFingerprint(String kind, Supplier<JsonArray> rows) {
        if (FINGERPRINTS.putIfAbsent(kind, Objects.requireNonNull(rows)) != null)
            throw new IllegalArgumentException("Duplicate fingerprint contributor " + kind);
    }

    public static synchronized JsonObject fingerprintEntries() {
        var entries = new JsonObject();
        FINGERPRINTS.forEach((kind, source) -> entries.add(kind, source.get().deepCopy()));
        return entries;
    }
}
