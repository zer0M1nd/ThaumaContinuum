package me.zer0m1nd.thaumacont.base.migration;

import java.util.Map;
import java.util.regex.Pattern;

/** The sole translation table between the published 1.20.1 namespaces and their successors. */
public final class SeriesNamespaces {
    private static final Map<String, String> FORWARD = load();

    private static Map<String, String> load() {
        var ids = new java.util.Properties();
        try (var in = SeriesNamespaces.class.getResourceAsStream("/META-INF/thauma-continuum/namespaces.properties")) {
            ids.load(java.util.Objects.requireNonNull(in, "Missing namespace migration table"));
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        return ids.stringPropertyNames().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(k -> k, ids::getProperty));
    }
    private static final Map<String, String> REVERSE = FORWARD.entrySet().stream().collect(
            java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));
    private static final Pattern QUALIFIED = Pattern.compile(
            // Research markers and book page references are case-sensitive strings, not ResourceLocations.
            "(?<![a-zA-Z0-9_.-])(" + String.join("|", FORWARD.keySet()) + ")(?=:[A-Za-z0-9_./-]+)");
    private static final Pattern CURRENT_QUALIFIED = Pattern.compile(
            "(?<![a-zA-Z0-9_.-])(" + String.join("|", REVERSE.keySet()) + ")(?=:[A-Za-z0-9_./-]+)");
    private static final Map<String, String> LANGUAGE_NAMES = languageNames();
    private static final Pattern LANGUAGE = Pattern.compile("(?<![A-Za-z0-9_-])(?:"
            + LANGUAGE_NAMES.keySet().stream().map(Pattern::quote).collect(java.util.stream.Collectors.joining("|"))
            + ")(?=[.:]|$)");

    private static Map<String, String> languageNames() {
        var names = new java.util.HashMap<>(FORWARD);
        for (String id : FORWARD.values()) {
            String suffix = id.equals("thaumacontinuum") ? "base" : id.substring(id.indexOf('_') + 1);
            names.put("me.zer0m1nd.thaumacont." + suffix, id);
        }
        return Map.copyOf(names);
    }

    private SeriesNamespaces() {}

    public static String current(String namespace) { return FORWARD.getOrDefault(namespace, namespace); }
    public static String former(String namespace) { return REVERSE.get(namespace); }

    static String formerReference(String text) {
        return CURRENT_QUALIFIED.matcher(text).replaceAll(match -> REVERSE.get(match.group(1)));
    }

    public static String reference(String text) {
        if (text.indexOf(':') < 0) return text;
        return QUALIFIED.matcher(text).replaceAll(match -> FORWARD.get(match.group(1)));
    }

    /** Third-party backups can restore old component keys after the world has already migrated. */
    public static <T> T savedEntry(Map<String, T> definitions, String key, T fallback) {
        T entry = definitions.get(key);
        if (entry != null) return entry;
        String current = reference(key);
        return current.equals(key) ? fallback : definitions.getOrDefault(current, fallback);
    }

    public static String languageKey(String key) {
        return LANGUAGE.matcher(key).replaceAll(match -> LANGUAGE_NAMES.get(match.group()));
    }

    public static String packId(String id) {
        if (id.startsWith("file/")) return id;
        if (id.startsWith("mod:") || id.startsWith("mod/")) return id.substring(0,4) + current(id.substring(4));
        String[] parts = id.split("/",-1);
        String head = parts[0];
        parts[0] = head.contains(":") ? reference(head) : filename(head);
        if (!parts[0].equals(head) || REVERSE.containsKey(head) || parts[0].equals("thaumacontinuum_original_resources")) {
            for (int i = 1; i < parts.length; i++)
                parts[i] = parts[i].contains(":") ? reference(parts[i]) : filename(parts[i]);
        }
        return String.join("/",parts);
    }

    public static String filename(String name) {
        String exact = FORWARD.get(name);
        if (exact != null) return exact;
        for (int i = 1; i < name.length(); i++) {
            if ("._-".indexOf(name.charAt(i)) < 0) continue;
            String prefix = FORWARD.get(name.substring(0, i));
            if (prefix != null) return prefix + name.substring(i);
        }
        return name;
    }
}
