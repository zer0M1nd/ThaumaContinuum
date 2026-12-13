package me.zer0m1nd.thaumacont.base.api.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.AbstractMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

/** Small field decoders shared by addon tables. Exceptions identify the invalid field for pack diagnostics. */
public final class PackFields {
    private PackFields() {}
    public static String id(JsonObject row, String key) {
        String value = GsonHelper.getAsString(row, key);
        if (value.isBlank() || ResourceLocation.tryParse(value) == null)
            throw new IllegalArgumentException(key + ": invalid resource id " + value);
        return value;
    }
    public static int integer(JsonObject row, String key, int min, int max) {
        JsonElement raw = row.get(key);
        if (raw == null || !raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(key + ": expected an integer");
        int value;
        try { value = raw.getAsBigDecimal().intValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException(key + ": expected an integer", e); }
        if (value < min || value > max) throw new IllegalArgumentException(key + ": expected " + min + ".." + max);
        return value;
    }
    public static Set<String> strings(JsonObject row, String key) {
        var result = new LinkedHashSet<String>();
        for (var element : GsonHelper.getAsJsonArray(row, key)) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString() || element.getAsString().isBlank())
                throw new IllegalArgumentException(key + ": expected nonempty strings");
            result.add(element.getAsString());
        }
        return Set.copyOf(result);
    }
    /** Retains an existing public Map field while making every lookup follow the current snapshot. */
    public static <T> Map<String,T> view(Supplier<Map<String,T>> snapshot) {
        return new AbstractMap<>() {
            @Override public T get(Object key) { return snapshot.get().get(key); }
            @Override public boolean containsKey(Object key) { return snapshot.get().containsKey(key); }
            @Override public Set<Entry<String,T>> entrySet() { return snapshot.get().entrySet(); }
        };
    }
}
