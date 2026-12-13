package me.zer0m1nd.thaumacont.base.research;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import me.zer0m1nd.thaumacont.base.resources.OriginalResources;

/** Small, guarded diffs. Resource-pack translations take precedence over stale corrections. */
public record BookTextPatches(Set<String> languages, List<String> protect, List<ProtectSpan> protectSpans, List<Patch> patches) {
    public BookTextPatches(Set<String> languages, List<String> protect, List<Patch> patches) {
        this(languages, protect, List.of(), patches);
    }

    public record ProtectSpan(String key, int start, int end, String sha256) {
        public Optional<String> resolve(String source) {
            if (source == null || source.equals(key) || start < 0 || end <= start || end > source.length()) return Optional.empty();
            String slice = source.substring(start, end);
            return OriginalResources.sha256(slice.getBytes(StandardCharsets.UTF_8)).equals(sha256) ? Optional.of(slice) : Optional.empty();
        }
    }

    public record Patch(Set<String> locales, Set<String> keys, String find, String replacement, int count, int start, int end, String sha256) {
        public Patch(Set<String> keys, String find, String replacement, int count) {
            this(Set.of("zh_cn", "zh_tw"), keys, find, replacement, count, -1, -1, "");
        }

        public String apply(String key, String source, Consumer<String> warning) {
            return apply("zh_cn", key, source, warning);
        }

        public String apply(String locale, String key, String source, Consumer<String> warning) {
            if (!locales.contains(locale) || !keys.contains(key) || source.equals(key)) return source;
            if (!sha256.isEmpty()) {
                if (start < 0 || end <= start || end > source.length()) return source;
                String slice = source.substring(start, end);
                if (!OriginalResources.sha256(slice.getBytes(StandardCharsets.UTF_8)).equals(sha256)) return source;
                return source.substring(0, start) + replacement + source.substring(end);
            }
            int hits = 0;
            for (int i = 0; (i = source.indexOf(find, i)) >= 0; i += find.length()) hits++;
            if (hits == 0) return source;
            if (hits != count) {
                warning.accept("Book text diff for " + key + ": expected " + count + " occurrences, found " + hits + "; skipped");
                return source;
            }
            return source.replace(find, replacement);
        }
    }

    private static List<String> strings(JsonArray array) {
        var values = new ArrayList<String>();
        for (var value : array) values.add(value.getAsString());
        return List.copyOf(values);
    }

    public static BookTextPatches decode(JsonObject json) {
        if (json.get("format").getAsInt() != 1) throw new IllegalArgumentException("Unsupported book text rules format");
        var languages = Set.copyOf(strings(json.getAsJsonArray("languages")));
        if (languages.isEmpty() || languages.stream().anyMatch(s -> !ChineseBookTypography.chinese(s)))
            throw new IllegalArgumentException("Book typography rules only support zh_cn/zh_tw");
        var protect = json.has("protect") ? strings(json.getAsJsonArray("protect")) : List.<String>of();
        var protectSpans = new ArrayList<ProtectSpan>();
        if (json.has("protect_spans")) for (var entry : json.getAsJsonArray("protect_spans")) {
            var s = entry.getAsJsonObject();
            String key = s.get("key").getAsString();
            int start = s.get("start").getAsInt(), end = s.get("end").getAsInt();
            String sha256 = s.get("sha256").getAsString().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || start < 0 || end <= start || !sha256.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("Invalid book text protect span");
            protectSpans.add(new ProtectSpan(key, start, end, sha256));
        }
        var patches = new ArrayList<Patch>();
        if (json.has("patches")) for (var entry : json.getAsJsonArray("patches")) {
            var p = entry.getAsJsonObject();
            Set<String> locales = p.has("locales") ? Set.copyOf(strings(p.getAsJsonArray("locales")))
                    : p.has("locale") ? Set.of(p.get("locale").getAsString()) : languages;
            if (locales.isEmpty() || !languages.containsAll(locales))
                throw new IllegalArgumentException("Invalid book text patch locale");
            Set<String> keys = p.has("keys") ? Set.copyOf(strings(p.getAsJsonArray("keys")))
                    : p.has("key") ? Set.of(p.get("key").getAsString()) : Set.of();
            if (keys.isEmpty()) throw new IllegalArgumentException("Book text diffs need keys");
            String replacement = p.get("replace").getAsString();
            if (p.has("sha256")) {
                if (p.has("find")) throw new IllegalArgumentException("Book text span diff cannot also declare find");
                int start = p.get("start").getAsInt(), end = p.get("end").getAsInt();
                String sha256 = p.get("sha256").getAsString().toLowerCase(Locale.ROOT);
                if (start < 0 || end <= start || !sha256.matches("[0-9a-f]{64}"))
                    throw new IllegalArgumentException("Invalid book text span diff");
                patches.add(new Patch(locales, keys, "", replacement, 1, start, end, sha256));
            } else {
                String find = p.get("find").getAsString();
                int count = p.get("count").getAsInt();
                if (find.isEmpty() || count < 1)
                    throw new IllegalArgumentException("Book text diffs need keys, nonempty find and positive count");
                patches.add(new Patch(locales, keys, find, replacement, count, -1, -1, ""));
            }
        }
        return new BookTextPatches(languages, protect, List.copyOf(protectSpans), List.copyOf(patches));
    }

    public String apply(String locale, String key, String source, Consumer<String> warning) {
        if (languages.contains(locale)) for (var patch : patches) source = patch.apply(locale, key, source, warning);
        return source;
    }
}
