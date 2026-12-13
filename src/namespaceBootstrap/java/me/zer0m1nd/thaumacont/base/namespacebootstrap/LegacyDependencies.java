package me.zer0m1nd.thaumacont.base.namespacebootstrap;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModValidator;
import net.minecraftforge.forgespi.language.*;

/** Preserve third-party mandatory, optional, sided, ordered and versioned Forge 47 dependencies. */
public final class LegacyDependencies implements IModLanguageProvider {
    public LegacyDependencies() {
        var aliases = new Properties();
        try (var in = LegacyDependencies.class.getResourceAsStream("/META-INF/thauma-continuum/namespaces.properties")) {
            aliases.load(Objects.requireNonNull(in));
        } catch (IOException e) { throw new UncheckedIOException(e); }
        // Forge 47 has no dependency-alias SPI. At this stage discovery is complete
        // (including Jar-in-Jar), but ModSorter has not validated or ordered the mods yet.
        try {
            var validator = FMLLoader.class.getDeclaredField("modValidator");
            var candidates = ModValidator.class.getDeclaredField("candidateMods");
            validator.setAccessible(true);
            candidates.setAccessible(true);
            var files = (List<?>) candidates.get(validator.get(null));
            Set<String> present = new HashSet<>();
            List<IModInfo> mods = new ArrayList<>();
            for (var file : files) {
                mods.addAll(((ModFile)file).getModInfos());
            }
            for (var mod : mods) present.add(mod.getModId());
            for (var mod : mods) {
                for (var dependency : mod.getDependencies()) {
                    String old = dependency.getModId(), current = aliases.getProperty(old);
                    if (current == null || !present.contains(current) || present.contains(old)) continue;
                    var identity = dependency.getClass().getDeclaredField("modId");
                    identity.setAccessible(true);
                    identity.set(dependency,current);
                    if (!current.equals(dependency.getModId())) throw new IllegalStateException("Forge dependency alias failed");
                }
            }
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot resolve saved Forge 47 mod identities",e); }
    }
    @Override public String name() { return "thaumacont_namespace_compat"; }
    @Override public Consumer<ModFileScanData> getFileVisitor() { return ignored -> {}; }
    @Override public <R extends ILifecycleEvent<R>> void consumeLifecycleEvent(Supplier<R> event) {}
}
