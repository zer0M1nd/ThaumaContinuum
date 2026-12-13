package me.zer0m1nd.thaumacont.base.migration;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.nbt.*;

/** Runs under Minecraft's level lock, before dimension codecs, Forge registries or chunks are read. */
public final class WorldNamespaceMigration {
    private static final String MARKER = ".thauma-continuum-namespaces-v1";
    private static final Gson JSON = new Gson();
    private record Change(String source, String target, String before, String after) {}
    private record TruncatedChunk(String region, int slot, int x, int z, long timestamp, int compression,
                                  String externalFile, int encodedBytes, String encodedSha256) {}
    private final Path world, work, staged, originals;
    private final List<Change> changes = new ArrayList<>();
    private final List<TruncatedChunk> truncated = new ArrayList<>();
    private final Set<Path> sources = new HashSet<>(), targets = new HashSet<>();

    private WorldNamespaceMigration(Path world, UUID id) {
        this.world = world;
        this.work = world.resolveSibling(".thauma-continuum-migrations").resolve(id.toString());
        this.staged = work.resolve("staged");
        this.originals = work.resolve("originals");
    }

    public static synchronized void open(Path directory) {
        Path world = directory.toAbsolutePath().normalize();
        Path marker = world.resolve(MARKER);
        try {
            if (Files.isSymbolicLink(world)) throw new IOException("Linked world directory: " + world);
            if (!Files.exists(marker) && !Files.isRegularFile(world.resolve("level.dat"))
                    && !Files.isRegularFile(world.resolve("level.dat_old"))) return;
            String state;
            if (Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid migration marker " + marker);
                state = Files.readString(marker).strip();
                if (state.startsWith("complete ")) { UUID.fromString(state.substring(9)); return; }
            } else {
                state = UUID.randomUUID().toString();
                atomicText(marker, state);
            }
            var migration = new WorldNamespaceMigration(world, UUID.fromString(state));
            migration.finish();
            atomicText(marker, "complete " + state);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot safely open " + world + " until namespace migration completes", e);
        }
    }

    private void finish() throws IOException {
        checkLinks(world.getParent(), work);
        checkLinks(work, staged);
        checkLinks(work, originals);
        Files.createDirectories(staged);
        Path manifest = work.resolve("changes.json");
        checkLinks(work, manifest);
        if (Files.isRegularFile(manifest)) {
            try (var reader = Files.newBufferedReader(manifest)) {
                changes.addAll(Arrays.asList(JSON.fromJson(reader, Change[].class)));
            }
        } else {
            try (var stream = Files.walk(world)) {
                // An external .mcc payload belongs to its .mca; process the latter first.
                var files = stream.filter(p -> !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS))
                        .sorted(Comparator.comparing((Path p) -> !p.toString().endsWith(".mca")).thenComparing(Path::toString))
                        .toList();
                for (Path file : files) {
                    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                        throw new IOException("Cannot safely migrate linked or non-regular world entry " + file);
                    prepare(file);
                }
            }
            for (Change change : changes) {
                Path src = inside(world, change.source), dest = inside(world, change.target);
                if (!src.equals(dest) && Files.exists(dest, LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Both old and new save paths exist: " + src + " / " + dest);
            }
            if (!truncated.isEmpty()) {
                atomicText(work.resolve("truncated-chunks.json"), JSON.toJson(truncated));
                LogUtils.getLogger().warn("Found {} chunks with pre-existing truncated NBT in {}. "
                        + "Keeping their bytes and backing up the affected files in {}. See {} for coordinates.",
                        truncated.size(), world, originals, work.resolve("truncated-chunks.json"));
            }
            atomicText(manifest, JSON.toJson(changes));
        }
        for (Change change : changes) commit(change);
        var previousDirectories = new TreeSet<Path>(Comparator.<Path>comparingInt(Path::getNameCount).reversed()
                .thenComparing(Path::toString));
        for (Change change : changes) {
            Path source = inside(world, change.source), target = inside(world, change.target);
            for (Path p = source.getParent(); !p.equals(world) && !target.startsWith(p); p = p.getParent())
                previousDirectories.add(p);
        }
        for (Path p : previousDirectories) {
            try { Files.deleteIfExists(p); }
            catch (DirectoryNotEmptyException retained) { /* Keep unrelated contents. */ }
        }
        LogUtils.getLogger().info("Migrated {} world files in {}. Original changed files: {}", changes.size(), world, originals);
    }

    private void prepare(Path file) throws IOException {
        if (sources.contains(file)) return;
        Path relative = world.relativize(file);
        String name = file.getFileName().toString();
        if (name.equals("session.lock") || name.equals(MARKER)) return;
        Path dest = destination(relative);
        Path temp = staged.resolve(dest);
        boolean changed = false;
        if (name.matches("r\\.-?\\d+\\.-?\\d+\\.mca")) {
            changed = RegionMigration.convert(file, temp, (external, payload) -> {
                Path target = destination(world.relativize(external));
                Path out = staged.resolve(target);
                Files.createDirectories(out.getParent());
                Files.write(out, payload);
                record(external, target, out);
            }, (slot, x, z, timestamp, codec, external, encoded) -> {
                try {
                    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded));
                    truncated.add(new TruncatedChunk(relative.toString().replace('\\','/'), slot, x, z, timestamp, codec,
                            external == null ? null : world.relativize(external).toString().replace('\\','/'),
                            encoded.length, digest));
                } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
            });
        } else if (name.endsWith(".dat") || name.endsWith(".dat_old") || name.endsWith(".nbt")) {
            changed = convertNbt(file, temp);
        } else if (name.endsWith(".json") && isWorldJson(relative)) {
            JsonElement input;
            try (var reader = Files.newBufferedReader(file)) { input = JsonParser.parseReader(reader); }
            JsonElement output = SavedIdentifiers.json(input, "");
            if (output != input) {
                Files.createDirectories(temp.getParent());
                Files.writeString(temp, JSON.toJson(output), StandardCharsets.UTF_8);
                changed = true;
            }
        }
        if (!changed && !relative.equals(dest)) {
            Files.createDirectories(temp.getParent());
            Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            changed = true;
        }
        if (changed) record(file, dest, temp);
    }

    private static boolean isWorldJson(Path relative) {
        String root = relative.getName(0).toString();
        return Set.of("stats","advancements","data","datapacks","dimensions","generated").contains(root);
    }

    private static Path destination(Path path) {
        Path result = Path.of("");
        String parent = "";
        for (int i = 0; i < path.getNameCount(); i++) {
            String part = path.getName(i).toString();
            if (parent.equals("dimensions") || parent.equals("generated") || parent.equals("data")
                    || parent.equals("assets") || parent.equals("serverconfig")) part = SeriesNamespaces.filename(part);
            if (parent.equals("data") && part.startsWith("command_storage_") && part.endsWith(".dat")) {
                String namespace = part.substring("command_storage_".length(), part.length() - 4);
                part = "command_storage_" + SeriesNamespaces.current(namespace) + ".dat";
            }
            result = result.resolve(part);
            parent = path.getName(i).toString();
        }
        return result;
    }

    private void record(Path source, Path dest, Path temp) throws IOException {
        if (!sources.add(source) || !targets.add(dest)) throw new IOException("Duplicate migration target: " + dest);
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) { channel.force(true); }
        changes.add(new Change(world.relativize(source).toString().replace('\\','/'), dest.toString().replace('\\','/'),
                Files.exists(source) ? sha256(source) : "", sha256(temp)));
    }

    private void commit(Change change) throws IOException {
        Path src = inside(world, change.source), dest = inside(world, change.target);
        Path backup = inside(originals, change.source), ready = inside(staged, change.target);
        boolean backedUp = Files.isRegularFile(backup, LinkOption.NOFOLLOW_LINKS);
        if (backedUp && !change.before.equals(sha256(backup))) throw new IOException("Damaged original backup: " + backup);
        if (!Files.exists(ready)) {
            if (Files.isRegularFile(dest) && change.after.equals(sha256(dest)) && (change.before.isEmpty() || backedUp)) return;
            throw new IOException("Missing staged migration data for " + dest);
        }
        if (!change.after.equals(sha256(ready))) throw new IOException("Damaged staged file: " + ready);
        if (!change.before.isEmpty() && !backedUp) {
            if (!Files.isRegularFile(src) || !change.before.equals(sha256(src))) throw new IOException("Source changed: " + src);
            Files.createDirectories(backup.getParent());
            Files.move(src, backup, StandardCopyOption.ATOMIC_MOVE);
        }
        if (Files.exists(dest, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Conflicting destination: " + dest);
        Files.createDirectories(dest.getParent());
        Files.move(ready, dest, StandardCopyOption.ATOMIC_MOVE);
    }

    private static boolean convertNbt(Path file, Path temp) throws IOException {
        if (Files.size(file) < 3) return false;
        int codec;
        WorldNbt input;
        try (var stream = new BufferedInputStream(Files.newInputStream(file))) {
            stream.mark(4);
            int a = stream.read(), b = stream.read();
            stream.reset();
            codec = a == 31 && b == 139 ? 1 : a == 10 ? 3 : (a & 15) == 8 && ((a << 8 | b) % 31 == 0) ? 2 : 0;
            if (codec == 0) return false;
            InputStream decoded = codec == 1 ? new GZIPInputStream(stream) : codec == 2 ? new InflaterInputStream(stream) : stream;
            try (var buffered = new BufferedInputStream(decoded)) {
                buffered.mark(1);
                if (buffered.read() != Tag.TAG_COMPOUND) return false;
                buffered.reset();
                input = WorldNbt.read(new DataInputStream(buffered));
            }
        }
        String name = SeriesNamespaces.filename(file.getFileName().toString());
        boolean knowledge = file.getParent().getFileName().toString().equals("data")
                && (name.equals("thaumacontinuum_knowledge.dat") || name.equals("thaumacontinuum_knowledge.dat_old"));
        Tag output = knowledge ? SavedGuidance.knowledge(input.value()) : SavedIdentifiers.nbt(input.value(), "");
        if (input.value() == output) return false;
        Files.createDirectories(temp.getParent());
        try (var raw = Files.newOutputStream(temp);
             var out = new DataOutputStream(codec == 1 ? new GZIPOutputStream(raw) : codec == 2 ? new DeflaterOutputStream(raw) : raw)) {
            input.write(output, out);
        }
        return true;
    }

    private static Path inside(Path root, String relative) throws IOException {
        Path result = root.resolve(relative.replace('\\','/')).normalize();
        if (!result.startsWith(root) || result.equals(root)) throw new IOException("Invalid migration path: " + relative);
        checkLinks(root,result);
        return result;
    }
    private static void checkLinks(Path root, Path target) throws IOException {
        Path current = root;
        if (Files.isSymbolicLink(root)) throw new IOException("Linked migration root: " + root);
        for (Path element : root.relativize(target)) {
            current = current.resolve(element);
            if (Files.isSymbolicLink(current)) throw new IOException("Linked migration path: " + current);
        }
    }
    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var in = new DigestInputStream(Files.newInputStream(file), digest)) { in.transferTo(OutputStream.nullOutputStream()); }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static void atomicText(Path dest, String text) throws IOException {
        Path temp = Files.createTempFile(dest.getParent(), ".namespace-", ".tmp");
        try {
            Files.writeString(temp, text);
            try (var channel = FileChannel.open(temp, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temp, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
}
