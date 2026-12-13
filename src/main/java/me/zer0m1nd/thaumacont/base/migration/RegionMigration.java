package me.zer0m1nd.thaumacont.base.migration;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import net.minecraft.nbt.*;

/** Rewrites occupied Anvil slots only, preserving slot coordinates, timestamps and external streams. */
final class RegionMigration {
    private static final int SECTOR = 4096;
    private static final Pattern NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    interface Sidecar { void write(Path path, byte[] payload) throws IOException; }
    interface Truncated {
        void preserve(int slot, int x, int z, long timestamp, int codec, Path sidecar, byte[] payload);
    }
    private RegionMigration() {}

    static boolean convert(Path region, Path staged, Sidecar sidecar, Truncated truncated) throws IOException {
        var match = NAME.matcher(region.getFileName().toString());
        if (!match.matches()) throw new IOException("Unrecognized Anvil file: " + region);
        int rx = Integer.parseInt(match.group(1)), rz = Integer.parseInt(match.group(2));
        Map<Integer, byte[]> replacements = new HashMap<>();
        boolean preserveRegion = false;
        try (var src = new RandomAccessFile(region.toFile(), "r")) {
            if (src.length() == 0) return false; // Vanilla creates empty files for some never-written regions.
            byte[] header = new byte[2 * SECTOR];
            src.readFully(header);
            var table = ByteBuffer.wrap(header);
            BitSet occupied = new BitSet();
            occupied.set(0, 2);
            for (int i = 0; i < 1024; i++) {
                int offset = table.getInt(i * 4);
                if (offset == 0) continue;
                int sector = offset >>> 8, count = offset & 255;
                if (sector < 2 || count == 0) throw new IOException("Invalid Anvil offset at slot " + i);
                src.seek((long)sector * SECTOR);
                int length = src.readInt();
                if (length < 1 || (long)length + src.getFilePointer() > src.length())
                    throw new IOException("Truncated chunk at slot " + i);
                int used = Math.toIntExact(((long)length + 4 + SECTOR - 1) / SECTOR);
                if (count == 255) count = Math.max(count, used);
                int nextOccupied = occupied.nextSetBit(sector);
                if (used > count || (nextOccupied >= 0 && nextOccupied < sector + used))
                    throw new IOException("Overlapping or invalid chunk at slot " + i);
                occupied.set(sector, sector + used);
                int encoding = src.readUnsignedByte();
                boolean external = (encoding & 128) != 0;
                int codec = encoding & 127;
                Path ext = region.resolveSibling("c." + (rx * 32 + i % 32) + "." + (rz * 32 + i / 32) + ".mcc");
                byte[] encoded;
                if (external) {
                    if (length != 1 || !Files.isRegularFile(ext, LinkOption.NOFOLLOW_LINKS))
                        throw new IOException("Invalid external chunk " + ext);
                    encoded = Files.readAllBytes(ext);
                } else {
                    encoded = new byte[length - 1];
                    src.readFully(encoded);
                }
                WorldNbt before;
                try (var stream = new EndOfPayload(decode(codec, new ByteArrayInputStream(encoded)))) {
                    try {
                        before = WorldNbt.read(new DataInputStream(stream));
                    } catch (IOException | RuntimeException failure) {
                        // The full on-disk record was read above. Only a clean end of its
                        // decoded payload during a failed NBT read can take this path.
                        if (!stream.ended || !completeEnvelope(codec, encoded)) throw failure;
                        if (external) sidecar.write(ext, encoded);
                        truncated.preserve(i, rx * 32 + i % 32, rz * 32 + i / 32,
                                Integer.toUnsignedLong(table.getInt(SECTOR + i * 4)),
                                codec, external ? ext : null, encoded);
                        preserveRegion = true;
                        continue;
                    }
                }
                Tag after = SavedIdentifiers.nbt(before.value(), "");
                if (after == before.value()) continue;
                var bytes = new ByteArrayOutputStream();
                try (var out = new DataOutputStream(encode(codec, bytes))) { before.write(after, out); }
                byte[] payload = bytes.toByteArray();
                if (external || payload.length + 5 > 255 * SECTOR) {
                    if (!external && Files.exists(ext)) throw new IOException("External chunk collision: " + ext);
                    sidecar.write(ext, payload);
                    if (!external) replacements.put(i, record(codec | 128, new byte[0]));
                } else {
                    replacements.put(i, record(codec, payload));
                }
            }
            if (replacements.isEmpty()) {
                if (!preserveRegion) return false;
                // Even if no valid slot changed, retain the entire source through
                // the normal migration journal before Minecraft can regenerate this chunk.
                Files.createDirectories(staged.getParent());
                Files.copy(region, staged, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                return true;
            }
            Files.createDirectories(staged.getParent());
            try (var out = new RandomAccessFile(staged.toFile(), "rw")) {
                out.setLength(0);
                out.seek(2L * SECTOR);
                for (int i = 0; i < 1024; i++) {
                    int old = table.getInt(i * 4);
                    if (old == 0) continue;
                    long at = out.getFilePointer();
                    byte[] replacement = replacements.get(i);
                    if (replacement != null) {
                        out.write(replacement);
                    } else {
                        src.seek((long)(old >>> 8) * SECTOR);
                        int length = src.readInt();
                        out.writeInt(length);
                        byte[] data = new byte[length];
                        src.readFully(data);
                        out.write(data);
                    }
                    int sectors = Math.toIntExact((out.getFilePointer() - at + SECTOR - 1) / SECTOR);
                    if (at / SECTOR > 0xffffff) throw new IOException("Region exceeds Anvil offset range: " + region);
                    table.putInt(i * 4, (int)(at / SECTOR) << 8 | Math.min(255, sectors));
                    out.seek(at + (long)sectors * SECTOR);
                }
                out.setLength(out.getFilePointer());
                out.seek(0);
                out.write(header);
                out.getFD().sync();
            }
            return true;
        } catch (RuntimeException | IOException e) {
            throw new IOException("Cannot migrate region " + region, e);
        }
    }

    private static final class EndOfPayload extends FilterInputStream {
        boolean ended;
        EndOfPayload(InputStream source) { super(source); }
        @Override public int read() throws IOException {
            int value = super.read();
            if (value == -1) ended = true;
            return value;
        }
        @Override public int read(byte[] bytes, int offset, int length) throws IOException {
            int count = super.read(bytes, offset, length);
            if (count == -1) ended = true;
            return count;
        }
    }

    private static boolean completeEnvelope(int codec, byte[] encoded) throws IOException {
        if (codec == 3) return true;
        if (codec == 1) {
            try (var stream = new GZIPInputStream(new ByteArrayInputStream(encoded))) {
                stream.transferTo(OutputStream.nullOutputStream());
                return true;
            }
        }
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(encoded);
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                if (inflater.inflate(buffer) == 0 && !inflater.finished()) return false;
            }
            return true;
        } catch (DataFormatException e) {
            throw new IOException("Invalid compressed chunk", e);
        } finally {
            inflater.end();
        }
    }

    private static byte[] record(int encoding, byte[] payload) {
        return ByteBuffer.allocate(5 + payload.length).putInt(1 + payload.length)
                .put((byte)encoding).put(payload).array();
    }
    private static InputStream decode(int codec, InputStream in) throws IOException {
        return switch (codec) {
            case 1 -> new GZIPInputStream(in);
            case 2 -> new InflaterInputStream(in);
            case 3 -> in;
            default -> throw new IOException("Unsupported region compression " + codec);
        };
    }
    private static OutputStream encode(int codec, OutputStream out) throws IOException {
        return switch (codec) {
            case 1 -> new GZIPOutputStream(out);
            case 2 -> new DeflaterOutputStream(out);
            case 3 -> out;
            default -> throw new IOException("Unsupported region compression " + codec);
        };
    }
}
