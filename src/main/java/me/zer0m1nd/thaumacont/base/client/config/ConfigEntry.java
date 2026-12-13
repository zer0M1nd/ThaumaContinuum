package me.zer0m1nd.thaumacont.base.client.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

/** Retain the actual path segments: a literal dot inside a segment is not a section separator. */
record ConfigEntry(List<String> path, ForgeConfigSpec.ValueSpec definition) {
    static List<ConfigEntry> all(ForgeConfigSpec spec) {
        var entries = new ArrayList<ConfigEntry>();
        collect(spec.getSpec(), List.of(), entries);
        entries.sort(Comparator.comparing(ConfigEntry::key));
        return entries;
    }

    private static void collect(UnmodifiableConfig tree, List<String> parent, List<ConfigEntry> entries) {
        for (var child : tree.entrySet()) {
            var path = new ArrayList<>(parent);
            path.add(child.getKey());
            Object node = child.getValue();
            if (node instanceof ForgeConfigSpec.ValueSpec value) entries.add(new ConfigEntry(List.copyOf(path), value));
            else if (node instanceof UnmodifiableConfig section) collect(section, path, entries);
            else throw new IllegalStateException("Unknown Forge config entry at " + path);
        }
    }

    String key() { return String.join(".", path); }

    static Component shown(String value) {
        String key = "thaumacont_config.value." + value.toLowerCase(java.util.Locale.ROOT);
        return Language.getInstance().has(key) ? Component.translatable(key) : Component.literal(value);
    }

    String helpText() {
        String comment = definition.getComment();
        if (comment == null || comment.isBlank()) return "";
        boolean chinese = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().startsWith("zh_");
        var lines = comment.lines().filter(line -> !line.isBlank())
                .filter(line -> chinese == line.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN))
                .toList();
        return lines.isEmpty() ? comment : String.join("\n", lines);
    }

    Component name() {
        String translated = definition.getTranslationKey();
        if (translated != null && Language.getInstance().has(translated)) return Component.translatable(translated);
        String comment = definition.getComment();
        if (comment != null && net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().startsWith("zh_")) {
            for (String line : comment.split("\\R")) {
                String phrase = line.split("[。；：，]| / ", 2)[0].strip();
                if (!phrase.isEmpty() && phrase.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN))
                    return Component.literal(phrase);
            }
        }
        String leaf = path.get(path.size() - 1).replace('_', ' ').replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        return Component.literal(leaf.isEmpty() ? key() : Character.toUpperCase(leaf.charAt(0)) + leaf.substring(1));
    }

    String display(Object value) {
        if (value instanceof List<?>) {
            var config = TomlFormat.newConfig();
            config.set("value", value);
            String line = new TomlWriter().writeToString(config);
            return line.substring(line.indexOf('=') + 1).strip();
        }
        return value instanceof Enum<?> choice ? choice.name() : String.valueOf(value);
    }

    List<String> choices() {
        Object initial = definition.getDefault();
        if (initial instanceof Boolean) return List.of("true", "false");
        if ("DETECT".equals(initial) && key().equals(me.zer0m1nd.thaumacont.base.download.DownloadPreferences.KEY))
            return Arrays.stream(me.zer0m1nd.thaumacont.base.download.DownloadPreferences.Mode.values()).map(Enum::name).filter(definition::test).toList();
        if (initial instanceof Enum<?> choice) return Arrays.stream(choice.getDeclaringClass().getEnumConstants())
                .filter(definition::test).map(Enum::name).toList();
        return List.of();
    }

    Object parse(String text) {
        Object initial = definition.getDefault();
        String trimmed = text.strip();
        Object result;
        if (initial instanceof String) result = text;
        else if (initial instanceof Boolean || initial instanceof Enum<?>) {
            result = choices().stream().filter(option -> option.equalsIgnoreCase(trimmed)).findFirst().orElseThrow();
            if (initial instanceof Boolean) result = Boolean.valueOf((String) result);
            else {
                Object selected = result;
                result = Arrays.stream(((Enum<?>) initial).getDeclaringClass().getEnumConstants())
                        .filter(e -> e.name().equals(selected)).findFirst().orElseThrow();
            }
        } else if (initial instanceof Integer) result = Integer.valueOf(trimmed);
        else if (initial instanceof Long) result = Long.valueOf(trimmed);
        else if (initial instanceof Double) result = Double.valueOf(trimmed);
        else if (initial instanceof Float) result = Float.valueOf(trimmed);
        else {
            var parsed = new TomlParser().parse("value = " + text);
            if (parsed.size() != 1 || !parsed.contains("value")) throw new IllegalArgumentException(key());
            result = parsed.get("value");
        }
        if (result instanceof Double d && !Double.isFinite(d) || result instanceof Float f && !Float.isFinite(f)
                || !definition.test(result)) throw new IllegalArgumentException(key());
        return result;
    }
}
