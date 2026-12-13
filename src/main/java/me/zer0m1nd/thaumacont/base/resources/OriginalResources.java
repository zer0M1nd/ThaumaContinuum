package me.zer0m1nd.thaumacont.base.resources;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.CRC32;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

/** Reads data only: no original classes are loaded or executed. */
public  class OriginalResources {
    public static final String DIRECTORY = "thaumacont";
    static final String LEGACY_DIRECTORY = "thaumcraft";
    public static final String REFERENCE_SHA256 = "3dba9786966974701578a658d1bb369bf35bdf5f363079f5ac9c4910a39113be";
    public static final long MAX_JAR_BYTES = 128L * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 32 * 1024 * 1024;
    private static final long MAX_RESOURCE_BYTES = 256L * 1024 * 1024;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private OriginalResources() {}

    /** Resolves {@code <gameDir>/thaumacont}, migrating any plain legacy {@code <gameDir>/thaumcraft} directory first. */
    public static synchronized Path directory(Path gameDirectory) throws IOException {
        Path game = gameDirectory.toAbsolutePath().normalize();
        Path current = game.resolve(DIRECTORY);
        Path legacy = game.resolve(LEGACY_DIRECTORY);
        if (Files.exists(current, LinkOption.NOFOLLOW_LINKS) && !plainDirectory(current))
            throw new IOException("Expected a plain directory for external resources: " + current);
        if (!Files.exists(legacy, LinkOption.NOFOLLOW_LINKS) || !plainDirectory(legacy))
            return current;
        if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
            try {
                Files.move(legacy, current, StandardCopyOption.ATOMIC_MOVE);
                return current;
            } catch (AtomicMoveNotSupportedException unsupported) {
                try {
                    Files.move(legacy, current);
                    return current;
                } catch (IOException fallbackToMerge) { /* Open handle on legacy root; merge entries below. */ }
            } catch (IOException fallbackToMerge) { /* Open handle on legacy root; merge entries below. */ }
        }
        Files.createDirectories(current);
        Files.walkFileTree(legacy, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (attrs.isSymbolicLink() || attrs.isOther() || !plainDirectory(dir))
                    return FileVisitResult.SKIP_SUBTREE;
                if (!dir.equals(legacy)) {
                    Path targetDir = current.resolve(legacy.relativize(dir));
                    if (!Files.exists(targetDir, LinkOption.NOFOLLOW_LINKS)) Files.createDirectories(targetDir);
                    else if (!plainDirectory(targetDir)) return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (!attrs.isRegularFile() || attrs.isSymbolicLink() || attrs.isOther())
                    return FileVisitResult.CONTINUE;
                Path targetFile = current.resolve(legacy.relativize(file));
                Path targetParent = targetFile.getParent();
                if (!Files.exists(targetParent, LinkOption.NOFOLLOW_LINKS)) Files.createDirectories(targetParent);
                if (!plainDirectory(targetParent)) return FileVisitResult.CONTINUE;
                if (!Files.exists(targetFile, LinkOption.NOFOLLOW_LINKS)) {
                    try {
                        Files.move(file, targetFile, StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException unsupported) {
                        Files.move(file, targetFile);
                    }
                } else if (Files.isRegularFile(targetFile, LinkOption.NOFOLLOW_LINKS) && Files.mismatch(file, targetFile) == -1) {
                    Files.deleteIfExists(file);
                }
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                if (failure != null) throw failure;
                try (var remaining = Files.list(dir)) {
                    if (remaining.findAny().isEmpty()) Files.deleteIfExists(dir);
                } catch (DirectoryNotEmptyException | AccessDeniedException preserved) {
                    /* Conflicting files, unfollowed links, or open handles stay untouched. */
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return current;
    }

    public static void migrateDirectory(Path gameDirectory) {
        try {
            directory(gameDirectory);
        } catch (IOException e) {
            LOG.warn("Could not complete external resource directory migration in {}", gameDirectory, e);
        }
    }

    static boolean plainDirectory(Path path) {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) return false;
        Path absolute = path.toAbsolutePath().normalize();
        try {
            if (Files.readAttributes(absolute, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isOther())
                return false;
            return absolute.toRealPath().equals(absolute.getParent().toRealPath().resolve(absolute.getFileName()));
        } catch (IOException inaccessible) { return false; }
    }

    public record Snapshot(Path file, String sha256, Map<String, byte[]> resources, String logoEntry) {
        public Snapshot(Path file, String sha256, Map<String, byte[]> resources) { this(file, sha256, resources, null); }
        public boolean reference() { return REFERENCE_SHA256.equals(sha256); }
    }

    /** A declaration for originals with absent or stale mcmod.info. The declared legacy class and version identify the release family.
     * @Mod is inspected as data and is never loaded as a class. */
    public record AnnotationIdentity(String classFile,String version,String sha256,String dependenciesPrefix) {
        public AnnotationIdentity(String classFile,String version,String sha256) {
            this(classFile,version,sha256,null);
        }
        public AnnotationIdentity {
            if(classFile==null||!classFile.matches("(?:[A-Za-z_$][A-Za-z0-9_$]*/)*[A-Za-z_$][A-Za-z0-9_$]*\\.class")
                    ||classFile.length()>512||version==null||version.isBlank()||version.length()>128
                    ||sha256==null||!sha256.matches("[0-9a-f]{64}")
                    ||(dependenciesPrefix!=null&&(dependenciesPrefix.isBlank()||dependenciesPrefix.length()>256)))
                throw new IllegalArgumentException("Invalid legacy annotation identity");
        }
    }

    public static List<Path> candidates(Path directory) throws IOException {
        Files.createDirectories(directory);
        try (var files = Files.list(directory)) {
            return files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        }
    }

    public static Map<String, String> mappings() throws IOException {
        var result = new LinkedHashMap<String, String>();
        try (var input = OriginalResources.class.getResourceAsStream("/META-INF/thauma-continuum/external-resources.tsv")) {
            if (input == null) throw new IOException("Missing external resource mapping");
            for (String line : new String(input.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var pair = line.split("\\t", -1);
                if (pair.length != 2 || !safePath(pair[0]) || !safePath(pair[1])
                        || result.putIfAbsent(pair[0], pair[1]) != null)
                    throw new IOException("Invalid external resource mapping: " + line);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    static String archiveHash(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_JAR_BYTES)
            throw new IOException("Invalid original JAR: " + file);
        try (var stream = Files.newInputStream(file)) {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            long count = 0;
            for (int n; (n = stream.read(buffer)) != -1;) {
                if ((count += n) > MAX_JAR_BYTES) throw new IOException("JAR exceeds 128 MiB");
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    /** Per-discovery index. Readers still verify the digest of the exact snapshot they consume. */
    static Map<Path,String> archiveHashes(Path directory) throws IOException {
        var hashes = new LinkedHashMap<Path,String>();
        for (Path file : candidates(directory)) {
            try { hashes.put(file, archiveHash(file)); }
            catch (IOException ignored) { /* Damaged or unreadable unrelated files aren't sources. */ }
        }
        return hashes;
    }

    static boolean safePath(String path) {
        return path.startsWith("assets/") && !path.toLowerCase(Locale.ROOT).endsWith(".class") && !path.contains("\\") && !path.contains(":")
                && Arrays.stream(path.split("/", -1)).noneMatch(s -> s.isEmpty() || s.equals(".") || s.equals(".."));
    }

    public static Snapshot read(Path file, Map<String, String> mapping) throws IOException {
        return read(file,mapping,"Thaumcraft",true);
    }
    public static Snapshot read(Path file,Map<String,String> mapping,String modId,boolean baseLanguages) throws IOException {
        return read(file, mapping, modId, "1.7.10", baseLanguages);
    }
    public static Snapshot read(Path file,Map<String,String> mapping,String modId,String minecraftVersion,boolean baseLanguages) throws IOException {
        return read(file, mapping, modId, minecraftVersion, baseLanguages, true,null);
    }
    public static Snapshot read(Path file,Map<String,String> mapping,String modId,String minecraftVersion,boolean baseLanguages,AnnotationIdentity identity) throws IOException {
        return read(file,mapping,modId,minecraftVersion,baseLanguages,true,identity);
    }

    // Thaumic Bases 1.3.1710.4 has no mcmod.info; its existing loader identifies resources by its complete map.
    static Snapshot readMappedAssets(Path file, Map<String,String> mapping) throws IOException {
        return read(file, mapping, null, "1.7.10", false, false,null);
    }

    private static Snapshot read(Path file, Map<String,String> mapping, String modId, String minecraftVersion, boolean baseLanguages, boolean metadataRequired,AnnotationIdentity identity) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Expected an original JAR: " + file);
        String identityPath=identity==null?null:identity.classFile();
        var wanted = new HashSet<>(mapping.values());
        if (wanted.stream().anyMatch(path -> !safePath(path))) throw new IOException("Expected an asset inside the original JAR");
        if (metadataRequired) wanted.add("mcmod.info");
        if (baseLanguages) {
            wanted.add("assets/thaumcraft/lang/en_US.lang");
            wanted.add("assets/thaumcraft/lang/zh_CN.lang");
            wanted.add("assets/thaumcraft/lang/zh_TW.lang");
        }
        // Reject unrelated archives using only the ZIP directory, without inflating classes/assets.
        // This is only a prefilter: accepted files still undergo the complete bounded snapshot check below.
        if (Files.size(file) > MAX_JAR_BYTES) throw new IOException("JAR exceeds 128 MiB");
        try (var index = new java.util.zip.ZipFile(file.toFile())) {
            if (index.size() > (metadataRequired ? 30000 : 10000)) throw new IOException("Too many JAR entries");
            // An explicitly declared identity covers archives without mcmod.info or with stale mcmod.info.
            // Inspect @Mod only as data; never load or execute the original classes.
            if(metadataRequired && identityPath!=null) {
                wanted.remove("mcmod.info");wanted.add(identityPath);
            }
            var missing = wanted.stream().filter(p -> index.getEntry(p) == null).sorted().toList();
            if (!missing.isEmpty()) throw new IOException("Missing " + missing.size() + " required resources, e.g. " + missing.get(0));
        }
        // Hash and read the same immutable snapshot, even if the player replaces the file later.
        byte[] archive;
        try (var input = Files.newInputStream(file)) {
            archive = input.readNBytes((int) MAX_JAR_BYTES + 1);
        }
        if (archive.length > MAX_JAR_BYTES) throw new IOException("JAR exceeds 128 MiB");
        var found = new HashMap<String, byte[]>();
        var optional = new HashSet<String>();
        mapping.values().stream().filter(path -> path.endsWith(".png")).forEach(path -> optional.add(path + ".mcmeta"));
        long total = 0;
        int entries = 0;
        int entryLimit = metadataRequired ? MAX_ENTRY_BYTES : 16 * 1024 * 1024;
        LegacyModLogo.Logo logo;
        // Inspect the directory of the verified bytes. Inflate only declared resources and identity metadata.
        try (var zip = new ZipFile(new SeekableInMemoryByteChannel(archive))) {
            var contents = zip.getEntries();
            while (contents.hasMoreElements()) {
                var entry = contents.nextElement();
                String name = entry.getName();
                long size = entry.getSize();
                if (++entries > (metadataRequired ? 30000 : 10000)) throw new IOException("Too many JAR entries");
                if (size < 0 || size > entryLimit || (total += size) > MAX_RESOURCE_BYTES)
                    throw new IOException("External resource size limit exceeded: " + name);
                if (!wanted.contains(name) && !optional.contains(name)) continue;
                if (entry.isDirectory() || found.containsKey(name)) throw new IOException("Invalid or duplicate resource: " + name);
                try (var input = zip.getInputStream(entry)) {
                    byte[] bytes = input.readNBytes((int) size + 1);
                    var crc = new CRC32();
                    crc.update(bytes);
                    if (bytes.length != size || crc.getValue() != entry.getCrc()) throw new IOException("Damaged resource: " + name);
                    found.put(name, bytes);
                }
            }
            logo = metadataRequired ? LegacyModLogo.find(zip,modId).orElse(null) : null;
        }
        var missing = wanted.stream().filter(p -> !found.containsKey(p)).sorted().toList();
        if (!missing.isEmpty()) throw new IOException("Missing " + missing.size() + " required resources, e.g. " + missing.get(0));
        if (metadataRequired && identity!=null) {
            var values=annotationValues(found.get(identityPath));
            if(!modId.equals(values.get("modid"))||!identity.version().equals(values.get("version"))
                    ||(identity.dependenciesPrefix()!=null&&!values.getOrDefault("dependencies","").startsWith(identity.dependenciesPrefix())))
                throw new IOException("Different declared legacy annotation identity");
        } else if (metadataRequired) try {
            var metadata=com.google.gson.JsonParser.parseString(new String(found.get("mcmod.info"),StandardCharsets.UTF_8));
            var rows=metadata.isJsonArray()?metadata.getAsJsonArray():metadata.getAsJsonObject().getAsJsonArray("modList");
            boolean match=false;
            if(rows!=null)for(var row:rows) {
                var mod=row.getAsJsonObject();
                if(mod.has("modid") && mod.get("modid").getAsString().equals(modId)
                        && mod.has("mcversion") && mod.get("mcversion").getAsString().equals(minecraftVersion))match=true;
            }
            if(!match)throw new IOException("Expected legacy modid "+modId+" for Minecraft "+minecraftVersion);
        }catch(RuntimeException failure) {throw new IOException("Invalid mcmod.info",failure);}
        if (logo != null) found.put(LegacyModLogo.CACHE_FILE, logo.bytes());
        if (identityPath != null) found.remove(identityPath);
        found.remove("mcmod.info");
        return new Snapshot(file.toAbsolutePath().normalize(), sha256(archive), Collections.unmodifiableMap(found), logo == null ? null : logo.entry());
    }

    private static Map<String,String> annotationValues(byte[] bytes) throws IOException {
        if(bytes==null)throw new IOException("Missing legacy identity metadata");
        var values=new HashMap<String,String>();
        try {
            new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor,boolean visible) {
                    if(!descriptor.equals("Lcpw/mods/fml/common/Mod;"))return null;
                    return new org.objectweb.asm.AnnotationVisitor(org.objectweb.asm.Opcodes.ASM9) {
                        @Override public void visit(String key,Object value){if(value instanceof String text)values.put(key,text);}
                    };
                }
            },org.objectweb.asm.ClassReader.SKIP_CODE|org.objectweb.asm.ClassReader.SKIP_DEBUG|org.objectweb.asm.ClassReader.SKIP_FRAMES);
        }catch(RuntimeException failure){throw new IOException("Invalid legacy identity metadata",failure);}
        return values;
    }

    public static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
