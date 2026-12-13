package me.zer0m1nd.thaumacont.base.api.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.fml.util.thread.EffectiveSide;

/** One row per stable ID. Higher packs replace or patch lower rows, regardless of filename. */
public final class PackDataTable<T> {
    public static final int MAX_SYNC_ROWS = 4096;
    public static final int MAX_SYNC_CHARS = 240_000;
    private static final Map<String, PackDataTable<?>> TABLES = new LinkedHashMap<>();
    private final String directory;
    private final boolean sync;
    private final Function<JsonObject, T> decode;
    private final Class<?> owner;
    private volatile Consumer<T> serverValidator;
    private volatile Snapshot<T> serverSnapshot;
    private volatile Map<String, T> clientSnapshot;
    private volatile Map<String, T> defaults = Map.of();
    private String defaultFile;
    private boolean defaultsInitialized;

    private PackDataTable(String directory, boolean sync, Function<JsonObject, T> decode, Class<?> owner) {
        this.directory = directory;
        this.sync = sync;
        this.decode = decode;
        this.owner = owner;
    }

    public static synchronized <T> PackDataTable<T> register(String directory, boolean sync, Function<JsonObject,T> decode) {
        if (!ResourceLocation.isValidPath(directory) || directory.isEmpty() || directory.startsWith("/") || directory.contains("..")) {
            throw new IllegalArgumentException("Invalid data directory " + directory);
        }
        var owner = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
        var table = new PackDataTable<>(directory, sync, Objects.requireNonNull(decode), owner);
        if (TABLES.putIfAbsent(directory, table) != null) throw new IllegalStateException("Already registered: " + directory);
        return table;
    }

    public synchronized PackDataTable<T> builtins(String namespace, String filename) {
        defaultFile = "/data/" + namespace + "/" + directory + "/" + filename + ".json";
        return this;
    }

    /** Cross-check live server registries after script handlers have been installed for this reload. */
    public PackDataTable<T> validateOnReload(Consumer<T> validator) {
        serverValidator = Objects.requireNonNull(validator);
        return this;
    }

    public static synchronized List<PackDataTable<?>> all() { return List.copyOf(TABLES.values()); }
    public String directory() { return directory; }
    public boolean synchronizedToClient() { return sync; }
    public Map<String,T> server() { var s = serverSnapshot; return s == null ? defaultValues() : s.values(); }
    public Map<String,T> client() { var s = clientSnapshot; return s == null ? defaultValues() : s; }
    public Map<String,T> values() { return EffectiveSide.get().isClient() && sync ? client() : server(); }

    public synchronized Map<String,T> defaultValues() {
        if (defaultFile == null || defaultsInitialized) return defaults;
        var errors = new ArrayList<String>();
        var rows = new Rows();
        try (var input = Objects.requireNonNull(owner.getResourceAsStream(defaultFile), defaultFile);
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            rows.apply(JsonParser.parseReader(reader), defaultFile, errors, null);
        } catch (IOException ex) {
            throw new IllegalStateException(defaultFile, ex);
        }
        if (!errors.isEmpty()) throw new IllegalStateException(String.join("\n", errors));
        defaults = Collections.unmodifiableMap(rows.values);
        defaultsInitialized = true;
        return defaults;
    }

    private record File(ResourceLocation id, Resource resource, int order) {}
    private record Snapshot<T>(Map<String,T> values, JsonArray rows) {}

    public void reload(ResourceManager manager) {
        var priority = new LinkedHashMap<String,Integer>();
        manager.listPacks().forEach(pack -> priority.put(pack.packId(), priority.size()));
        var files = new ArrayList<File>();
        manager.listResourceStacks(directory, id -> id.getPath().endsWith(".json")).forEach((id, stack) ->
                stack.forEach(res -> files.add(new File(id, res, priority.getOrDefault(res.sourcePackId(), -1)))));
        files.sort(Comparator.comparingInt(File::order).thenComparing(File::id));
        var rows = new Rows();
        var errors = new ArrayList<String>();
        for (File file : files) {
            String source = file.resource().sourcePackId() + "/" + file.id();
            try (var reader = file.resource().openAsReader()) {
                rows.apply(JsonParser.parseReader(reader), source, errors, serverValidator);
            } catch (IOException | RuntimeException ex) {
                errors.add(source + ": " + ex.getMessage());
            }
        }
        var json = new JsonArray();
        if (sync) rows.raw.values().forEach(json::add);
        serverSnapshot = new Snapshot<>(Collections.unmodifiableMap(rows.values), json);
        PackDataProblems.replace(directory, errors);
    }

    private final class Rows {
        private final Map<String,JsonObject> raw = new LinkedHashMap<>();
        private final Map<String,T> values = new LinkedHashMap<>();
        private int wireLength = 2;

        void apply(JsonElement document, String source, List<String> errors, Consumer<T> validator) {
            var root = document.getAsJsonObject();
            if (!root.has("format") || root.get("format").getAsBigDecimal().intValueExact() != 1)
                throw new IllegalArgumentException("Expected format 1");
            var entries = root.getAsJsonArray("entries");
            if (entries == null) throw new IllegalArgumentException("Missing entries");
            for (int index = 0; index < entries.size(); index++) {
                String id = "?";
                try {
                    var row = entries.get(index).getAsJsonObject();
                    if (!row.has("id") || !row.get("id").isJsonPrimitive() || !row.getAsJsonPrimitive("id").isString())
                        throw new IllegalArgumentException("Missing string id");
                    id = row.get("id").getAsString();
                    if (id.isBlank() || id.length() > 256) throw new IllegalArgumentException("Invalid id");
                    JsonObject previous = raw.get(id);
                    if (flag(row, "remove")) {
                        if (previous != null && sync) wireLength -= previous.toString().length() + 1;
                        raw.remove(id);
                        values.remove(id);
                        continue;
                    }
                    boolean patch = flag(row, "patch");
                    if (patch && previous == null) throw new IllegalArgumentException("Cannot patch missing id");
                    JsonObject merged = patch ? previous.deepCopy() : new JsonObject();
                    row.entrySet().forEach(field -> merged.add(field.getKey(), field.getValue().deepCopy()));
                    merged.remove("patch");
                    merged.remove("remove");
                    T parsed = Objects.requireNonNull(decode.apply(merged.deepCopy()), "decoder returned null");
                    if (validator != null) validator.accept(parsed);
                    if (sync) {
                        int size = wireLength + merged.toString().length() + 1
                                - (previous == null ? 0 : previous.toString().length() + 1);
                        if (size > MAX_SYNC_CHARS || previous == null && raw.size() >= MAX_SYNC_ROWS)
                            throw new IllegalArgumentException("Client snapshot limit exceeded");
                        wireLength = size;
                    }
                    raw.put(id, merged);
                    values.put(id, parsed);
                } catch (RuntimeException ex) {
                    errors.add(PackDataProblems.source(source, root, index) + " entries[" + index + "] id=" + id + ": " + ex.getMessage());
                }
            }
        }
    }

    private static boolean flag(JsonObject row, String name) {
        if (!row.has(name)) return false;
        var primitive = row.getAsJsonPrimitive(name);
        if (!primitive.isBoolean()) throw new IllegalArgumentException("Expected boolean " + name);
        return primitive.getAsBoolean();
    }

    public JsonArray networkRows() {
        var snapshot = serverSnapshot;
        return snapshot == null ? new JsonArray() : snapshot.rows().deepCopy();
    }

    public void acceptServerRows(JsonArray rows) {
        if (!sync || rows.size() > MAX_SYNC_ROWS) throw new IllegalArgumentException("Invalid client table " + directory);
        var values = new LinkedHashMap<String,T>();
        for (var entry : rows) {
            var row = entry.getAsJsonObject();
            String id = row.get("id").getAsString();
            if (values.putIfAbsent(id, Objects.requireNonNull(decode.apply(row))) != null)
                throw new IllegalArgumentException("Duplicate synchronized id " + id);
        }
        clientSnapshot = Collections.unmodifiableMap(values);
    }

    public void clearClient() { clientSnapshot = null; }
    public void clearServer() { serverSnapshot = null; }
}
