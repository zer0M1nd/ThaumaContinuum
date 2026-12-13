package me.zer0m1nd.thaumacont.base.client.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;
import me.zer0m1nd.thaumacont.base.aspect.inference.InferenceFiles;
import static me.zer0m1nd.thaumacont.base.client.config.SeriesConfigScreens.label;

/** Hand-authored inputs that are deliberately outside Forge's TOML lifecycle. */
final class ExtraConfigFiles {
    static void add(String id, ConfigListScreen screen, List<ConfigListScreen.Row> rows) throws IOException {
        if (id.equals("thaumacontinuum")) {
            rows.add(new ConfigListScreen.Row(label("skips"),label("skips.help"),()->screen.open(()->
                    new me.zer0m1nd.thaumacont.base.download.ui.DownloadSkipSettings(screen,me.zer0m1nd.thaumacont.base.download.DownloadSkips.resources(FMLPaths.GAMEDIR.get())))));
            for (String name : List.of("item-fallback", "keyword-fallback", "verify")) {
                boolean keywords = name.equals("keyword-fallback");
                String initial = keywords ? new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                        .toJson(InferenceFiles.defaultKeywords()) : "{}";
                addFile(screen, rows, InferenceFiles.directory().resolve(name + ".json"), name, initial,
                        text -> validRules(text, keywords), false);
            }
        } else if (id.equals("thaumacont_warp")) {
            addFile(screen, rows, FMLPaths.CONFIGDIR.get().resolve("thaumacont_warp/normal.txt"), "syllables", "",
                    ExtraConfigFiles::validSyllables, true);
        }
    }

    private static void addFile(ConfigListScreen screen, List<ConfigListScreen.Row> rows, Path path,
                                String key, String initial, Predicate<String> valid, boolean optional) {
        var name = label(key);
        var help = label(key + ".help");
        rows.add(new ConfigListScreen.Row(name, Component.literal(path.getFileName().toString()).append("\n").append(help),
                () -> screen.open(() -> {
                    try {
                        boolean existed = Files.exists(path);
                        String current = existed ? Files.readString(path) : initial;
                        return new ValueScreen(screen, name, help, current, initial, List.of(), true, false, valid, value -> {
                            if (Files.exists(path) != existed || existed && !Files.readString(path).equals(current))
                                throw new IOException(label("changed").getString());
                            if (optional && value.isBlank()) Files.deleteIfExists(path);
                            else ConfigFile.writeText(path, value + (value.endsWith("\n") ? "" : "\n"));
                        });
                    } catch (IOException failure) {
                        return new ConfigListScreen(screen, name, help, s -> { throw failure; });
                    }
                })));
    }

    private static boolean validSyllables(String text) {
        if (text.isBlank()) return true;
        boolean first = false, middle = false, last = false;
        for (String raw : text.lines().toList()) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("-")) first |= !line.substring(1).isBlank();
            else if (line.startsWith("+")) last |= !line.substring(1).isBlank();
            else middle = true;
        }
        return first && middle && last;
    }

    private static boolean validRules(String text, boolean keywords) {
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            if (!keywords) return root.entrySet().stream().allMatch(entry -> amounts(entry.getValue()));
            if (!root.has("rules")) return root.size() == 0;
            for (var element : root.getAsJsonArray("rules")) {
                var rule = element.getAsJsonObject();
                Pattern.compile(rule.get("pattern").getAsString());
                if (!amounts(rule.get("aspects"))) return false;
                if (rule.has("kinds")) for (var kind : rule.getAsJsonArray("kinds"))
                    if (!kind.isJsonPrimitive() || !kind.getAsJsonPrimitive().isString()) return false;
            }
            return true;
        } catch (RuntimeException e) { return false; }
    }

    private static boolean amounts(JsonElement value) {
        return value != null && value.isJsonObject() && value.getAsJsonObject().entrySet().stream().allMatch(e ->
                e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()
                        && e.getValue().getAsBigDecimal().intValueExact() >= 0
                        && e.getValue().getAsBigDecimal().intValueExact() <= 10000);
    }
    private ExtraConfigFiles() {}
}
