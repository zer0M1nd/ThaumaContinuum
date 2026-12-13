package me.zer0m1nd.thaumacont.base.resources;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.niofs.union.UnionFileSystem;
import cpw.mods.niofs.union.UnionFileSystemProvider;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.security.CodeSigner;
import java.util.*;
import java.util.jar.Attributes;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModInfo;

/** Forge 47 reads the logo from the owning mod file, outside Minecraft's resource-pack stack.
 * Publish a normal logoFile and expose that single PNG to both direct mod-file and pack readers. */
final class ForgeModLogos {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    static synchronized void update(Map<String, OriginalResources.Snapshot> images) {
        try {
            // These two discovery objects are constructed before the game layer and have no setters.
            Field logoFile = ModInfo.class.getDeclaredField("logoFile");
            Field jar = ModFile.class.getDeclaredField("jar");
            logoFile.setAccessible(true);
            jar.setAccessible(true);
            for (var owningFile : ModList.get().getModFiles()) {
                var requested = new LinkedHashMap<String,Logo>();
                var names = new LinkedHashMap<ModInfo,String>();
                for (var info : owningFile.getMods()) {
                    if (!(info instanceof ModInfo mod) || !images.containsKey(mod.getModId())) continue;
                    var source = images.get(mod.getModId());
                    String name = null;
                    if (source != null && source.logoEntry() != null) {
                        var logo = Logo.from(source);
                        name = "thaumacont-logo-" + mod.getModId() + "-" + logo.imageHash() + ".png";
                        requested.put(name, logo);
                    }
                    names.put(mod,name);
                }
                if (names.isEmpty()) continue;
                var file = owningFile.getFile();
                var current = file.getSecureJar();
                var old = current instanceof LogoResources view ? view : null;
                var original = old == null ? current : old.original;
                var view = old;
                if (old == null ? !requested.isEmpty() : !requested.equals(old.logos)) {
                    view = requested.isEmpty() ? null : new LogoResources(original,requested);
                    jar.set(file, view == null ? original : view);
                    if (old != null) old.close();
                }
                for (var entry : names.entrySet()) {
                    String name = entry.getValue();
                    logoFile.set(entry.getKey(), view != null && view.images.containsKey(name) ? Optional.of(name) : Optional.empty());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.warn("Cannot publish original mod logos to Forge metadata", failure);
        }
    }

    record Logo(Path archive, String archiveHash, String entry, String imageHash, int size) {
        static Logo from(OriginalResources.Snapshot snapshot) {
            byte[] bytes = snapshot.resources().get(LegacyModLogo.CACHE_FILE);
            return new Logo(snapshot.file(),snapshot.sha256(),snapshot.logoEntry(),OriginalResources.sha256(bytes),bytes.length);
        }
    }

    /** The original jar still supplies the module, packages, services and signatures. The alternate
     * resource root allows callers using getRootPath().resolve(logoFile) to read the same PNG. */
    static final class LogoResources implements SecureJar, AutoCloseable {
        private final SecureJar original;
        private final Map<String,Logo> logos = new HashMap<>();
        private final Map<String,Path> images = new HashMap<>();
        private final Map<Path,FileSystem> archives = new HashMap<>();
        private final UnionFileSystem view;

        LogoResources(SecureJar original, Map<String,Logo> requested) {
            this.original = original;
            var links = net.minecraft.server.packs.linkfs.LinkFileSystem.builder();
            try {
                for (var entry : requested.entrySet()) {
                    String name = entry.getKey();
                    var logo = entry.getValue();
                    try {
                        FileSystem archive = archives.get(logo.archive());
                        if (archive == null) {
                            archive = FileSystems.newFileSystem(logo.archive(), Map.of());
                            archives.put(logo.archive(),archive);
                        }
                        Path image = archive.getPath("/" + logo.entry());
                        try (var input = Files.newInputStream(image)) {
                            byte[] bytes = input.readNBytes(logo.size() + 1);
                            if (bytes.length != logo.size() || !OriginalResources.sha256(bytes).equals(logo.imageHash()))
                                throw new IOException("Original logo changed: " + logo.archive());
                        }
                        links.put(List.of(name),image);
                        images.put(name,image);
                        logos.put(name,logo);
                    } catch (IOException | RuntimeException failure) { LOGGER.warn("Cannot expose original logo {}",name,failure); }
                }
                var root = original.getRootPath().toAbsolutePath();
                var provider = (UnionFileSystemProvider) root.getFileSystem().provider();
                view = provider.newFileSystem((entry, base) -> true, root, links.build("thaumacont-logos").getPath("/"));
            } catch (RuntimeException failure) {
                closeArchives();
                throw failure;
            }
        }
        private void closeArchives() {
            for (var archive : archives.values()) try { archive.close(); }
            catch (IOException e) { LOGGER.warn("Cannot close original logo archive",e); }
        }
        @Override public void close() { try { view.close(); } finally { closeArchives(); } }

        @Override public Path getPath(String first, String... more) {
            var path = original.getPath(first, more);
            if (path.getFileName() == null || path.toString().isEmpty()) return getRootPath();
            return path.getNameCount() == 1 ? images.getOrDefault(path.getFileName().toString(),path) : path;
        }
        @Override public Path getRootPath() { return view.getRoot(); }
        @Override public Status verifyPath(Path path) {
            if (path.getFileSystem() == view) {
                String relative = view.getRoot().relativize(path.toAbsolutePath()).toString();
                return images.containsKey(relative) ? Status.NONE : original.verifyPath(original.getPath(relative));
            }
            if (images.containsValue(path)) return Status.NONE;
            return original.verifyPath(path);
        }
        @Override public ModuleDataProvider moduleDataProvider() { return original.moduleDataProvider(); }
        @Override public Path getPrimaryPath() { return original.getPrimaryPath(); }
        @Override public CodeSigner[] getManifestSigners() { return original.getManifestSigners(); }
        @Override public Status getFileStatus(String name) { return images.containsKey(name) ? Status.NONE : original.getFileStatus(name); }
        @Override public Attributes getTrustedManifestEntries(String name) { return original.getTrustedManifestEntries(name); }
        @Override public boolean hasSecurityData() { return original.hasSecurityData(); }
        @Override public Set<String> getPackages() { return original.getPackages(); }
        @Override public List<Provider> getProviders() { return original.getProviders(); }
        @Override public String name() { return original.name(); }
    }

    private ForgeModLogos() {}
}
