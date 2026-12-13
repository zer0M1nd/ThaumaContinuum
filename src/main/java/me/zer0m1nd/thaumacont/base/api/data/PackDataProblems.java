package me.zer0m1nd.thaumacont.base.api.data;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Diagnostics for the most recent load of each independently reloadable directory. */
@Mod.EventBusSubscriber(modid = "thaumacontinuum")
public final class PackDataProblems {
    private static final ConcurrentHashMap<String, List<String>> LATEST = new ConcurrentHashMap<>();

    private PackDataProblems() {}

    /** Attach the script call site when a virtual datapack supplied it. Keep the pack path in all cases. */
    public static String source(String packPath, com.google.gson.JsonObject document, int row) {
        var lines = document.get("script_lines");
        if (lines == null || !lines.isJsonArray() || row < 0 || row >= lines.getAsJsonArray().size()) return packPath;
        var value = lines.getAsJsonArray().get(row);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return packPath;
        String line = value.getAsString();
        if (line.isBlank() || line.length() > 512 || line.chars().anyMatch(Character::isISOControl)) return packPath;
        return packPath + " (" + line + ")";
    }

    public static void replace(String directory, List<String> problems) {
        if (problems.isEmpty()) {
            LATEST.remove(directory);
            return;
        }
        var copy = List.copyOf(problems);
        LATEST.put(directory, copy);
        copy.forEach(problem -> LogUtils.getLogger().error("[{}] {}", directory, problem));
        LogUtils.getLogger().warn("{} loaded with {} data errors", directory, copy.size());
    }

    public static List<String> latest() {
        return new TreeMap<>(LATEST).entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(p -> e.getKey() + ": " + p)).toList();
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("thaumacontinuum").then(Commands.literal("data")
                .requires(source -> source.hasPermission(2)).then(Commands.literal("check").executes(ctx -> {
                    var errors = latest();
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.thaumacontinuum.data.check", errors.size()), false);
                    errors.forEach(message -> ctx.getSource().sendFailure(Component.literal(message)));
                    return errors.size();
                }))));
    }
}
