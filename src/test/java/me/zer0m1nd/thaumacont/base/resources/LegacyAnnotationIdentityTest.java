package me.zer0m1nd.thaumacont.base.resources;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import static org.junit.jupiter.api.Assertions.*;

class LegacyAnnotationIdentityTest {
    @TempDir Path directory;
    private static final String ENTRY = "legacy/example/ExampleLegacyMod.class";
    private static final String ASSET = "assets/example_legacy/test.png";
    private static final Map<String, String> MAPPING = Map.of("assets/example_addon/test.png", ASSET);

    private Path archive(String id, String version, String dependencies, String mcmodInfo) throws IOException {
        var writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_7, Opcodes.ACC_PUBLIC, ENTRY.substring(0, ENTRY.length() - 6), null, "java/lang/Object", null);
        var annotation = writer.visitAnnotation("Lcpw/mods/fml/common/Mod;", true);
        annotation.visit("modid", id);
        annotation.visit("version", version);
        if (dependencies != null) annotation.visit("dependencies", dependencies);
        annotation.visitEnd();
        writer.visitEnd();
        var path = directory.resolve(UUID.randomUUID() + ".jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry(ENTRY));
            zip.write(writer.toByteArray());
            zip.closeEntry();
            if (mcmodInfo != null) {
                zip.putNextEntry(new ZipEntry("mcmod.info"));
                zip.write(mcmodInfo.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry(ASSET));
            zip.write(new byte[]{1, 2, 3});
            zip.closeEntry();
        }
        return path;
    }

    @Test void acceptsVerifiedLegacyAnnotationWithoutMcmodInfoOrExecutingClass() throws Exception {
        var file = archive("ExampleLegacy", "1.7.10-1.3", "required-after:Thaumcraft", null);
        var id = new OriginalResources.AnnotationIdentity(ENTRY, "1.7.10-1.3", OriginalResources.sha256(Files.readAllBytes(file)));
        assertArrayEquals(new byte[]{1, 2, 3}, OriginalResources.read(file, MAPPING, "ExampleLegacy", "1.7.10", false, id).resources().get(ASSET));
    }

    @Test void explicitPinnedIdentitySupersedesStaleMcmodInfoAndRejectsMismatches() throws Exception {
        var stale = archive("ExampleLegacy", "0.6.0", null, "[{\"modid\":\"ExampleLegacy\",\"mcversion\":\"1.7.2\"}]");
        var hash = OriginalResources.sha256(Files.readAllBytes(stale));
        var identity = new OriginalResources.AnnotationIdentity(ENTRY, "0.6.0", hash);
        assertThrows(IOException.class, () -> OriginalResources.read(stale, MAPPING, "ExampleLegacy", "1.7.10", false));
        assertArrayEquals(new byte[]{1, 2, 3}, OriginalResources.read(stale, MAPPING, "ExampleLegacy", "1.7.10", false, identity).resources().get(ASSET));
        assertEquals(hash, OriginalResources.read(stale, MAPPING, "ExampleLegacy", "1.7.10", false,
                new OriginalResources.AnnotationIdentity(ENTRY, "0.6.0", "0".repeat(64))).sha256());
        for (var bad : List.of(
                new OriginalResources.AnnotationIdentity(ENTRY, "wrong", hash),
                new OriginalResources.AnnotationIdentity("wrong/Main.class", "0.6.0", hash))) {
            assertThrows(IOException.class, () -> OriginalResources.read(stale, MAPPING, "ExampleLegacy", "1.7.10", false, bad));
        }
        assertThrows(IOException.class, () -> OriginalResources.read(stale, MAPPING, "wrong-modid", "1.7.10", false, identity));
        assertThrows(IllegalArgumentException.class, () -> new OriginalResources.AnnotationIdentity("../Bad.class", "1", "0".repeat(64)));
    }
}
