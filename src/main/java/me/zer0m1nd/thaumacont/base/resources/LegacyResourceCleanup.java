package me.zer0m1nd.thaumacont.base.resources;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Removes files owned by the former extractor. A directory name alone never establishes ownership. */
final class LegacyResourceCleanup {
    static final String MANIFEST = ".original-resources.json";
    private static final Pattern CONVERTED = Pattern.compile("(?:[0-9a-f]{64}-[0-9]+|[a-z0-9_-]+-[0-9a-f]{64})-[0-9a-f]{16}");
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    static void unused(Path game, List<OriginalResourceDownloads.Target> targets) throws IOException {
        var active = new HashSet<String>();
        for (var target : targets) active.add(OriginalResourceDownloads.archiveId(target.legacyModId(),target.minecraftVersion()));
        Path originals = OriginalResources.directory(game);
        for (Path dir : directories(originals)) {
            String name = dir.getFileName().toString();
            if (!active.contains(name)) {
                try { cleanManifest(dir, null); }
                catch (IOException locked) { LOG.warn("Will retry legacy resource cleanup for {}", dir, locked); }
            }
        }
        var caches = new ArrayList<>(directories(game.resolve(".thaumacontinuum-cache")));
        caches.addAll(directories(game.resolve(".thaumcraft-cache")));
        for (Path dir : caches) {
            try {
                String name = dir.getFileName().toString();
                if ((CONVERTED.matcher(name).matches() || name.matches("legacy-localization-[0-9a-f]{64}")) && oldPack(dir)) {
                    prune(dir, OriginalResources::safePath, "pack.mcmeta", Set.of("complete.txt"));
                } else if (dir.getFileName().toString().equals("mod-logos")) {
                    prune(dir, path -> path.matches("[a-z0-9_-]+/tc4-logo-[a-z0-9_-]+-[0-9a-f]{64}\\.png"), null, Set.of());
                }
            } catch (IOException locked) { LOG.warn("Will retry legacy resource cleanup for {}", dir, locked); }
        }
    }

    static void replaced(Path game, String id, OriginalResources.Snapshot verified) {
        try {
            Path root = OriginalResources.directory(game);
            Path dir = root.resolve(id);
            if (plainDirectory(root) && plainDirectory(dir)) {
                cleanManifest(dir, verified);
            }
        } catch (IOException locked) {
            LOG.warn("Will retry legacy resource cleanup for {}", id, locked);
        }
    }

    private static List<Path> directories(Path root) throws IOException {
        if (!plainDirectory(root)) return List.of();
        try (var children = Files.list(root)) { return children.filter(LegacyResourceCleanup::plainDirectory).toList(); }
    }

    private static boolean plainDirectory(Path path) {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) return false;
        Path absolute = path.toAbsolutePath().normalize();
        try { return absolute.toRealPath().equals(absolute.getParent().toRealPath().resolve(absolute.getFileName())); }
        catch (IOException inaccessible) { return false; }
    }

    private static boolean oldPack(Path dir) {
        Path meta = dir.resolve("pack.mcmeta");
        try {
            if (!Files.isRegularFile(meta, LinkOption.NOFOLLOW_LINKS) || Files.size(meta) > 4096) return false;
            String description = JsonParser.parseString(Files.readString(meta)).getAsJsonObject()
                    .getAsJsonObject("pack").get("description").getAsString();
            return description.equals("Local addon resources") || description.equals("Local Thaumcraft 4 resources")
                    || description.equals("Thaumcraft 1.7.10 Chinese fallback (CFPA)");
        } catch (IOException | RuntimeException invalid) { return false; }
    }

    private static void cleanManifest(Path dir, OriginalResources.Snapshot replacement) throws IOException {
        Path marker = dir.resolve(MANIFEST);
        Set<String> known = new HashSet<>();
        boolean identified = false;
        if (Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS) && Files.size(marker) <= 4 * 1024 * 1024) {
            try {
                var m = JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
                String id = OriginalResourceDownloads.archiveId(m.get("modid").getAsString(), m.get("minecraft_version").getAsString());
                String name = dir.getFileName().toString();
                if (m.get("format").getAsInt() != 1 || !(id.equals(name) || name.matches("\\.extract-[0-9]+|\\.previous-[0-9a-fA-F-]{36}"))
                        || !m.get("source_sha256").getAsString().matches("[0-9a-f]{64}")) return;
                for (var entry : m.getAsJsonObject("files").entrySet()) {
                    if ((OriginalResources.safePath(entry.getKey()) || LegacyModLogo.CACHE_FILE.equals(entry.getKey()))
                            && entry.getValue().getAsString().matches("[0-9a-f]{64}")) known.add(entry.getKey());
                }
                identified = true;
            } catch (RuntimeException malformed) { LOG.debug("Incomplete legacy resource manifest {}", marker); }
        }
        if (!identified && replacement == null) return;
        if (replacement != null) {
            for (String key : replacement.resources().keySet())
                if (OriginalResources.safePath(key) || LegacyModLogo.CACHE_FILE.equals(key)) known.add(key);
        }
        prune(dir, known::contains, MANIFEST, Set.of());
    }

    /** Walk real directory entries without following links or resolving a manifest-supplied path. */
    private static void prune(Path dir, Predicate<String> owned, String marker, Set<String> extra) throws IOException {
        Set<Path> emptied = new HashSet<>();
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) {
                return attrs.isOther() || attrs.isSymbolicLink() || !plainDirectory(path) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
                String name = dir.relativize(path).toString().replace('\\','/');
                if (attrs.isRegularFile() && (owned.test(name) || extra.contains(name)) && Files.deleteIfExists(path))
                    emptied.add(path.getParent());
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path path, IOException failure) throws IOException {
                if (failure != null) throw failure;
                if (path.equals(dir) && marker != null && Files.isRegularFile(dir.resolve(marker), LinkOption.NOFOLLOW_LINKS))
                    Files.deleteIfExists(dir.resolve(marker));
                if (!path.equals(dir) && !emptied.contains(path) && !path.startsWith(dir.resolve("assets"))) return FileVisitResult.CONTINUE;
                try { if (Files.deleteIfExists(path)) emptied.add(path.getParent()); }
                catch (DirectoryNotEmptyException preserved) { /* Unmanaged files stay in place. */ }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private LegacyResourceCleanup() {}
}
