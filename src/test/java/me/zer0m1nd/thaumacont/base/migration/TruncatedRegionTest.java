package me.zer0m1nd.thaumacont.base.migration;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class TruncatedRegionTest {
    @TempDir Path root;
    private static final int SECTOR = 4096;

    private static byte[] nbt(String id) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeByte(10); out.writeUTF("");
            out.writeByte(8); out.writeUTF("id"); out.writeUTF(id);
            out.writeByte(0);
        }
        return bytes.toByteArray();
    }
    private static byte[] encode(int codec, byte[] raw) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = switch (codec) {
                case 1 -> new GZIPOutputStream(bytes);
                case 2 -> new DeflaterOutputStream(bytes);
                default -> bytes;
        }) { out.write(raw); }
        return bytes.toByteArray();
    }
    private record Chunk(int slot, int codec, byte[] bytes) {}
    private Path region(Chunk... records) throws Exception {
        Path world = root.resolve("world"), directory = world.resolve("DIM-1/region");
        Files.createDirectories(directory);
        Files.write(world.resolve("level.dat"), nbt("minecraft:stone"));
        byte[] all = new byte[(records.length+3)*SECTOR];
        var table = ByteBuffer.wrap(all);
        for (int i=0; i<records.length; i++) {
            Chunk rec = records[i];
            table.putInt(rec.slot*4, ((2+i)<<8)|1);
            table.putInt(SECTOR+rec.slot*4, -3);
            table.position((2+i)*SECTOR);
            table.putInt(rec.bytes.length+1).put((byte)rec.codec).put(rec.bytes);
        }
        // An unallocated sector can contain older data useful in recovery.
        Arrays.fill(all,(records.length+2)*SECTOR,all.length,(byte)0x6d);
        Path path = directory.resolve("r.-1.0.mca");
        return Files.write(path, all);
    }
    private byte[] payload(byte[] all, int slot, int codec) {
        var buf = ByteBuffer.wrap(all);
        assertEquals(-3, buf.getInt(SECTOR+4*slot));
        int sector = buf.getInt(slot*4) >>> 8;
        assertTrue(sector >= 2);
        buf.position(sector*SECTOR);
        int size = buf.getInt()-1;
        assertEquals(codec,Byte.toUnsignedInt(buf.get()));
        byte[] result = new byte[size]; buf.get(result); return result;
    }
    private Path transaction() throws Exception {
        String marker = Files.readString(root.resolve("world/.thauma-continuum-namespaces-v1")).strip();
        assertTrue(marker.startsWith("complete "));
        return root.resolve(".thauma-continuum-migrations").resolve(UUID.fromString(marker.substring(9)).toString());
    }

    @ParameterizedTest @ValueSource(ints={1,2,3})
    void keepsTruncatedNbtAndConvertsHealthyNeighbors(int codec) throws Exception {
        byte[] old = nbt("thaumcraft:wand"), shortNbt = encode(codec, Arrays.copyOf(old,old.length-1));
        Path dir = root.resolve("world"), file = region(new Chunk(955,codec,shortNbt),new Chunk(3,3,old));
        byte[] source = Files.readAllBytes(file);
        WorldNamespaceMigration.open(dir);
        Path tx = transaction();
        byte[] saved = Files.readAllBytes(file);
        assertArrayEquals(source, Files.readAllBytes(tx.resolve("originals/DIM-1/region/r.-1.0.mca")));
        assertArrayEquals(shortNbt,payload(saved,955,codec));
        assertArrayEquals(nbt("thaumacontinuum:wand"),payload(saved,3,3));
        var report = JsonParser.parseString(Files.readString(tx.resolve("truncated-chunks.json"))).getAsJsonArray();
        assertEquals(1, report.size());
        var warning = report.get(0).getAsJsonObject();
        assertEquals(-5, warning.get("x").getAsInt()); assertEquals(29, warning.get("z").getAsInt());
        assertEquals(4294967293L, warning.get("timestamp").getAsLong());
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(shortNbt)),
                warning.get("encodedSha256").getAsString());
        WorldNamespaceMigration.open(dir);
        assertArrayEquals(saved, Files.readAllBytes(file));
    }

    @Test void retainsEntireOriginalForAnExternalTruncatedSlotWithNoChangedNeighbor() throws Exception {
        byte[] old=nbt("thaumcraft:wand"), bad=encode(2,Arrays.copyOf(old,old.length-1));
        Path file=region(new Chunk(955,130,new byte[0]),new Chunk(3,3,nbt("minecraft:stone")));
        Path ext=file.resolveSibling("c.-5.29.mcc"); Files.write(ext,bad);
        byte[] raw=Files.readAllBytes(file);
        WorldNamespaceMigration.open(root.resolve("world"));
        Path tx=transaction();
        assertArrayEquals(raw, Files.readAllBytes(tx.resolve("originals/DIM-1/region/r.-1.0.mca")));
        assertArrayEquals(raw, Files.readAllBytes(file));
        assertArrayEquals(bad, Files.readAllBytes(ext));
        assertArrayEquals(bad, Files.readAllBytes(tx.resolve("originals/DIM-1/region/c.-5.29.mcc")));
        var warning=JsonParser.parseString(Files.readString(tx.resolve("truncated-chunks.json"))).getAsJsonArray().get(0).getAsJsonObject();
        assertEquals("DIM-1/region/c.-5.29.mcc",warning.get("externalFile").getAsString());
    }

    @Test void doesNotTreatACompressionFailureAsCleanNbtEof() throws Exception {
        byte[] gz=encode(1,nbt("thaumcraft:wand"));
        Path file=region(new Chunk(955,1,Arrays.copyOf(gz,gz.length-5)));
        byte[] original=Files.readAllBytes(file);
        assertThrows(IllegalStateException.class,()->WorldNamespaceMigration.open(root.resolve("world")));
        assertArrayEquals(original,Files.readAllBytes(file));
        assertFalse(Files.readString(root.resolve("world/.thauma-continuum-namespaces-v1")).startsWith("complete "));
    }
    @Test void rejectsMissingExternalDataAndInvalidLocations() throws Exception {
        Path file=region(new Chunk(955,130,new byte[0]));
        assertThrows(IllegalStateException.class,()->WorldNamespaceMigration.open(root.resolve("world")));
        byte[] raw=Files.readAllBytes(file);
        ByteBuffer.wrap(raw).putInt(955*4,(1<<8)|1); Files.write(file,raw);
        assertThrows(IllegalStateException.class,()->WorldNamespaceMigration.open(root.resolve("world")));
        assertArrayEquals(raw,Files.readAllBytes(file));
    }
    @Test void rejectsAnUnexpectedRootTagWithAvailableData() throws Exception {
        Path file=region(new Chunk(0,3,new byte[]{1,0,0,1}));
        byte[] original=Files.readAllBytes(file);
        assertThrows(IllegalStateException.class,()->WorldNamespaceMigration.open(root.resolve("world")));
        assertArrayEquals(original, Files.readAllBytes(file));
    }
}
