package me.zer0m1nd.thaumacont.base.client.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLPaths;
import static me.zer0m1nd.thaumacont.base.client.config.SeriesConfigScreens.label;

final class ConfigPages {
    static ConfigListScreen forMod(Screen parent, String id, String name) {
        return new ConfigListScreen(parent, Component.literal(name), label("files"), screen -> {
            var rows = new ArrayList<ConfigListScreen.Row>();
            for (var config : ConfigFile.forOwner(id)) {
                var scope = scope(config);
                var title = Component.literal(config.getFileName()).append(" · ").append(scope);
                rows.add(new ConfigListScreen.Row(title, scope, () -> screen.open(() -> {
                    if (config.getType() == ModConfig.Type.SERVER) return targets(screen, config);
                    Path path = FMLPaths.CONFIGDIR.get().resolve(config.getFileName());
                    return entries(screen, new ConfigFile(config, path, null, false), scope);
                })));
            }
            ExtraConfigFiles.add(id, screen, rows);
            return rows;
        });
    }

    private static Component scope(ModConfig config) {
        return label(switch (config.getType()) { case CLIENT -> "client"; case COMMON -> "common"; case SERVER -> "server"; });
    }

    private static ConfigListScreen targets(Screen parent, ModConfig config) {
        return new ConfigListScreen(parent, Component.literal(config.getFileName()), label("choose_world"), screen -> {
            var rows = new ArrayList<ConfigListScreen.Row>();
            Minecraft mc = Minecraft.getInstance();
            var active = mc.getSingleplayerServer();
            if (active != null) {
                Path file = active.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve(config.getFileName());
                target(rows, screen, new ConfigFile(config, file, null, false), label("current_world", active.getWorldData().getLevelName()));
            } else if (mc.getConnection() != null) {
                target(rows, screen, new ConfigFile(config, null, null, true), label("remote"));
            }
            target(rows, screen, new ConfigFile(config, ConfigFile.template(config), null, false), label("new_worlds"));
            if (mc.level == null) {
                var worlds = mc.getLevelSource().findLevelCandidates().levels().stream()
                        .sorted(Comparator.comparing(w -> w.directoryName())).toList();
                for (var world : worlds) {
                    String name = world.directoryName();
                    Path file = world.path().resolve("serverconfig").resolve(config.getFileName());
                    target(rows, screen, new ConfigFile(config, file, name, false), label("saved_world", name));
                }
            }
            return rows;
        });
    }

    private static void target(List<ConfigListScreen.Row> rows, ConfigListScreen parent, ConfigFile file, Component name) {
        rows.add(new ConfigListScreen.Row(name, file.remote() ? label("read_only") : Component.literal(file.path().toString()),
                () -> parent.open(() -> entries(parent, file, name))));
    }

    private static ConfigListScreen entries(Screen parent, ConfigFile file, Component scope) {
        return new ConfigListScreen(parent, Component.literal(file.config().getFileName()), scope, screen -> {
            var values = file.read();
            var rows = new ArrayList<ConfigListScreen.Row>();
            for (var entry : ConfigEntry.all(file.spec())) {
                String value = file.value(values, entry);
                String defaultValue = entry.display(entry.definition().getDefault());
                String comment = entry.helpText();
                var help = Component.literal(entry.key());
                if (comment != null && !comment.isBlank()) help.append("\n").append(comment);
                if (entry.definition().getRange() != null) {
                    var range = entry.definition().getRange();
                    help.append("\n").append(label("range", range.getMin() + " – " + range.getMax()));
                }
                if (entry.definition().needsWorldRestart()) help.append("\n").append(label("restart"));
                var summary = entry.name().copy().append("  =  ").append(ConfigEntry.shown(value.replace('\n', ' ')));
                rows.add(new ConfigListScreen.Row(summary, help, () -> screen.open(() ->
                        new ValueScreen(screen, entry.name(), help, value, defaultValue, entry.choices(),
                                entry.definition().getDefault() instanceof List<?>, file.remote(), s -> {
                                    try { entry.parse(s); return true; }
                                    catch (RuntimeException e) { return false; }
                                }, s -> file.save(entry, value, s)))));
            }
            return rows;
        });
    }

    static Component failure(Exception error) {
        me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.warn("Configuration editor", error);
        return label("error", error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName());
    }

    private ConfigPages() {}
}
