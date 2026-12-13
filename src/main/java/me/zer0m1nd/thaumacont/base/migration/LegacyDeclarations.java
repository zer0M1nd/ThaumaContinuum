package me.zer0m1nd.thaumacont.base.migration;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.forgespi.language.IModInfo;

/** Third-party add-ons may still ship startup declarations under the old API folder. */
public final class LegacyDeclarations {
    private LegacyDeclarations() {}
    public static Path find(IModInfo mod, String filename) {
        var file = mod.getOwningFile().getFile();
        String name = "thaumacontinuum";
        Path current = file.findResource("data", mod.getModId(), name, filename);
        if (Files.isRegularFile(current)) return current;
        Path legacy = file.findResource("data", mod.getModId(), SeriesNamespaces.former(name), filename);
        return Files.isRegularFile(legacy) ? legacy : current;
    }
}
