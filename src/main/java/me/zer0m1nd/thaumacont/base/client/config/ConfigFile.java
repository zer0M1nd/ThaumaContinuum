package me.zer0m1nd.thaumacont.base.client.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLPaths;
import me.zer0m1nd.thaumacont.base.api.config.MigratingConfigSpec;

/** A target is one specific instance file, world, new-world template, or synced remote snapshot. */
record ConfigFile(ModConfig config, Path path, String offlineWorld, boolean remote) {
    static List<ModConfig> forOwner(String id) {
        return ConfigTracker.INSTANCE.fileMap().values().stream().filter(c -> c.getModId().equals(id))
                .sorted(Comparator.comparing(ModConfig::getType).thenComparing(ModConfig::getFileName)).toList();
    }

    static Path template(ModConfig config) {
        return FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(config.getFileName());
    }

    ForgeConfigSpec spec() {
        if (config.getSpec() instanceof MigratingConfigSpec migration) return migration.delegate();
        if (config.getSpec() instanceof ForgeConfigSpec spec) return spec;
        throw new IllegalStateException("Unsupported configuration schema: " + config.getFileName());
    }

    CommentedConfig read() throws IOException {
        if (remote) {
            if (Minecraft.getInstance().getSingleplayerServer() != null || Minecraft.getInstance().getConnection() == null
                    || config.getConfigData() == null) throw new IOException("Server configuration is no longer available");
            return config.getConfigData();
        }
        // No autosave: opening, searching or cancelling must never create or change a config file.
        return snapshot(false);
    }

    private CommentedConfig snapshot(boolean saving) throws IOException {
        try (var data = CommentedFileConfig.builder(path).sync().onFileNotFound(FileNotFoundAction.READ_NOTHING).build()) {
            if (Files.exists(path)) {
                data.load();
            } else if (config.getType() == ModConfig.Type.SERVER && !path.equals(template(config)) && Files.isRegularFile(template(config))) {
                try (var defaults = CommentedFileConfig.of(template(config))) {
                    defaults.load();
                    data.putAll(defaults);
                    data.putAllComments(defaults);
                }
            }
            if (config.getSpec() instanceof MigratingConfigSpec migration) migration.migrate(data, saving && Files.isRegularFile(path));
            if (data.isEmpty()) spec().correct(data);
            var copy = CommentedConfig.copy(data);
            copy.putAllComments(data);
            return copy;
        }
    }

    String value(CommentedConfig data, ConfigEntry entry) {
        return entry.display(data.getOrElse(entry.path(), entry.definition()::getDefault));
    }

    void save(ConfigEntry entry, String expected, String input) throws IOException, net.minecraft.world.level.validation.ContentValidationException {
        if (remote) throw new IOException("Remote server configuration is read-only");
        var parsed = entry.parse(input);
        if (offlineWorld == null) {
            writeEntry(entry, expected, parsed);
            return;
        }
        var storage = Minecraft.getInstance().getLevelSource();
        if (!storage.levelExists(offlineWorld)) throw new IOException("World is no longer available");
        try (var access = storage.validateAndCreateAccess(offlineWorld)) {
            Path locked = access.getLevelPath(LevelResource.ROOT).resolve("serverconfig").resolve(config.getFileName());
            if (!locked.normalize().equals(path.normalize())) throw new IOException("World directory changed");
            writeEntry(entry, expected, parsed);
        }
    }

    private void writeEntry(ConfigEntry entry, String expected, Object parsed) throws IOException {
        synchronized (config) {
            // NightConfig watches ENTRY_MODIFY. Use Forge's actual file for loaded configs so that
            // normal reload events reach their owners on systems where an atomic move signals only CREATE.
            if (config.getConfigData() instanceof CommentedFileConfig live && Files.exists(path)
                    && Files.isSameFile(path, live.getNioPath())) {
                live.load();
                if (!value(live, entry).equals(expected)) throw new IOException(SeriesConfigScreens.label("changed").getString());
                live.set(entry.path(), parsed instanceof Enum<?> choice ? choice.name() : parsed);
                config.save();
                spec().afterReload();
                return;
            }
            var data = snapshot(true);
            if (!value(data, entry).equals(expected)) throw new IOException(SeriesConfigScreens.label("changed").getString());
            data.set(entry.path(), parsed instanceof Enum<?> choice ? choice.name() : parsed);
            if (entry.definition().getComment() != null) data.setComment(entry.path(), entry.definition().getComment());
            writeText(path, new TomlWriter().writeToString(data));
        }
    }

    static void writeText(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path draft = Files.createTempFile(file.getParent(), ".config-edit-", ".tmp");
        try {
            Files.writeString(draft, text);
            try { Files.move(draft, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(draft); }
    }
}
