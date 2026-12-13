package me.zer0m1nd.thaumacont.base.resources;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LegacyResourceMigrationTest {
    @TempDir Path game;
    private static final String IMAGE = "assets/example/icon.png";
    private static final String USER = "assets/example/notes.txt";
    private static final byte[] DATA = {1,2,3};

    private byte[] archive() throws IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var e : Map.of("mcmod.info","[{\"modid\":\"Example\",\"mcversion\":\"1.7.10\"}]".getBytes(), IMAGE, DATA).entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey())); zip.write(e.getValue()); zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private Path unpacked(String modId) throws IOException {
        return unpackedIn("thaumacont", modId);
    }

    private Path unpackedIn(String folder, String modId) throws IOException {
        Path dir = game.resolve(folder).resolve(OriginalResourceDownloads.archiveId(modId,"1.7.10"));
        Files.createDirectories(dir.resolve(IMAGE).getParent());
        Files.write(dir.resolve(IMAGE),DATA);
        var m = new JsonObject();
        m.addProperty("format",1);m.addProperty("modid",modId);m.addProperty("minecraft_version","1.7.10");
        m.addProperty("source_sha256","0".repeat(64));
        var files = new JsonObject();files.addProperty(IMAGE,OriginalResources.sha256(DATA));
        m.add("files",files);
        Files.writeString(dir.resolve(LegacyResourceCleanup.MANIFEST),m.toString());
        return dir;
    }

    private OriginalResourceDownloads.Target target(byte[] bytes) {
        return new OriginalResourceDownloads.Target("addon","Example","Example",OriginalResources.sha256(bytes),
                "https://mediafilez.forgecdn.net/files/1000/100/example.jar",Map.of("assets/addon/icon.png",IMAGE),false,false);
    }

    @Test void oldAssetsNeverSatisfyStartupAndOnlyManagedFilesAreRemovedAfterVerifiedReplacement() throws Exception {
        byte[] bytes=archive();
        var target=target(bytes);var task=new OriginalArchiveTask(game,target);
        Path old=unpacked("Example");Files.writeString(old.resolve(USER),"player file");
        var inactive=unpacked("RemovedAddon");
        Path saved=Files.writeString(game.resolve("thaumacont/friends.txt"),"friend");
        Path other=Files.createDirectories(game.resolve("thaumacont/my-assets"));
        Files.writeString(other.resolve("keep"),"user");
        LegacyResourceCleanup.unused(game,List.of(target));
        assertTrue(Files.notExists(inactive));assertTrue(Files.exists(old.resolve(IMAGE)));
        assertTrue(OriginalResources.candidates(old.getParent()).isEmpty());
        assertThrows(IOException.class,()->target.read(old));assertNull(task.local());
        assertThrows(IOException.class,()->task.prepareDownload(task.item().links().get(0),p->Files.write(p,DATA)));
        assertTrue(Files.exists(old.resolve(IMAGE)));
        try(var received=task.prepareDownload(task.item().links().get(0),p->Files.write(p,bytes))) { received.apply(); }
        assertArrayEquals(bytes,Files.readAllBytes(task.archivePath(target.sha256())));
        assertFalse(Files.exists(old.resolve(IMAGE)));assertFalse(Files.exists(old.resolve(LegacyResourceCleanup.MANIFEST)));
        assertEquals("player file",Files.readString(old.resolve(USER)));assertEquals("friend",Files.readString(saved));
        assertEquals("user",Files.readString(other.resolve("keep")));
        try (var local=task.local()) { assertEquals("",local.apply()); }
        assertEquals(List.of(task.archivePath(target.sha256())),OriginalResources.candidates(old.getParent()));
    }

    @Test void missingOrDamagedManifestIsRecoveredUsingTheReplacementArchive() throws Exception {
        byte[] bytes=archive();var target=target(bytes);var task=new OriginalArchiveTask(game,target);
        Path root=Files.createDirectories(game.resolve("thaumacont"));
        Files.write(root.resolve("manual.jar"),bytes);
        for (String marker:List.of("", "{broken")) {
            Path old=unpacked("Example");
            if (marker.isEmpty()) Files.delete(old.resolve(LegacyResourceCleanup.MANIFEST));
            else Files.writeString(old.resolve(LegacyResourceCleanup.MANIFEST),marker);
            try(var local=task.local()) {local.apply();}
            assertFalse(Files.exists(old));
        }
    }

    @Test void onlyFormerConversionPacksAndOriginalLogoFilesAreCleaned() throws Exception {
        Path root=game.resolve(".thaumacontinuum-cache");
        String hash="0".repeat(64),suffix="1".repeat(16);
        for (var name:List.of(hash+"-6-"+suffix,"addon-"+hash+"-"+suffix,"mine-"+hash+"-"+suffix)) {
            Path pack=root.resolve(name);
            Files.createDirectories(pack.resolve(IMAGE).getParent());Files.write(pack.resolve(IMAGE),DATA);
            String desc=name.startsWith("mine")?"Player pack":name.startsWith("addon")?"Local addon resources":"Local Thaumcraft 4 resources";
            Files.writeString(pack.resolve("pack.mcmeta"),"{\"pack\":{\"description\":\""+desc+"\"}}");
        }
        Path logos=Files.createDirectories(root.resolve("mod-logos/addon"));
        Files.write(logos.resolve("tc4-logo-addon-"+hash+".png"),DATA);Files.writeString(logos.resolve("photo.png"),"mine");
        Files.writeString(root.resolve("selection.properties"),"saved");
        LegacyResourceCleanup.unused(game,List.of());
        assertFalse(Files.exists(root.resolve(hash+"-6-"+suffix)));assertFalse(Files.exists(root.resolve("addon-"+hash+"-"+suffix)));
        assertArrayEquals(DATA,Files.readAllBytes(root.resolve("mine-"+hash+"-"+suffix).resolve(IMAGE)));
        assertFalse(Files.exists(logos.resolve("tc4-logo-addon-"+hash+".png")));
        assertEquals("mine",Files.readString(logos.resolve("photo.png")));
        assertEquals("saved",Files.readString(root.resolve("selection.properties")));
    }

    @Test void aChangedStagedDownloadCannotReplaceAnInstalledJar() throws Exception {
        byte[] bytes=archive();var target=target(bytes);var task=new OriginalArchiveTask(game,target);
        Path[] stage={null};
        try(var received=task.prepareDownload(task.item().links().get(0),p->{stage[0]=p;Files.write(p,bytes);})) {
            Files.writeString(stage[0],"replacement");
            assertThrows(IOException.class,received::apply);
        }
        assertFalse(Files.exists(stage[0]));
        assertFalse(Files.exists(task.archivePath(target.sha256())));
    }

    @Test void manifestTraversalAndLinkedSubtreesCannotTouchAFileOutsideTheCache() throws Exception {
        var old=unpacked("Example");
        Path external=Files.createDirectories(game.resolve("player-data"));
        Files.writeString(external.resolve("keep.png"),"outside");
        Path linked=old.resolve("assets/shared");
        if (System.getProperty("os.name").startsWith("Windows")) {
            var process=new ProcessBuilder("cmd","/c","mklink","/J",linked.toString(),external.toString()).redirectErrorStream(true).start();
            assertEquals(0,process.waitFor(),new String(process.getInputStream().readAllBytes()));
        } else Files.createSymbolicLink(linked,external);
        try {
            var marker=old.resolve(LegacyResourceCleanup.MANIFEST);
            var json=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
            json.getAsJsonObject("files").addProperty("assets/shared/keep.png","0".repeat(64));
            json.getAsJsonObject("files").addProperty("../../player-data/keep.png","0".repeat(64));
            Files.writeString(marker,json.toString());
            LegacyResourceCleanup.unused(game,List.of());
            assertFalse(Files.exists(old.resolve(IMAGE)));
            assertEquals("outside",Files.readString(external.resolve("keep.png")));
        } finally { Files.deleteIfExists(linked); }
    }

    private static byte[] baseArchive(String content) throws IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("mcmod.info"));
            zip.write("[{\"modid\":\"Thaumcraft\",\"mcversion\":\"1.7.10\"}]".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
            for (String entry : List.of(IMAGE, "assets/thaumcraft/lang/en_US.lang",
                    "assets/thaumcraft/lang/zh_CN.lang", "assets/thaumcraft/lang/zh_TW.lang")) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test void existingLegacyThaumcraftDirectoryMigratesToThaumacontPreservingFilesAndSelection() throws Exception {
        byte[] addonBytes = archive();
        byte[] baseA = baseArchive("variant-a"), baseB = baseArchive("variant-b");
        Path legacy = Files.createDirectories(game.resolve("thaumcraft"));
        Files.write(legacy.resolve("Example-1.7.10.jar"), addonBytes);
        Files.write(legacy.resolve("a.jar"), baseA);
        Path legacySelected = Files.write(legacy.resolve("b.jar"), baseB);
        Files.writeString(legacy.resolve("friends.txt"), "friend");
        Files.writeString(Files.createDirectories(legacy.resolve("my-assets")).resolve("keep"), "user");
        unpackedIn("thaumcraft", "Example");
        unpackedIn("thaumcraft", "RemovedAddon");

        var remembered = new Properties();
        remembered.setProperty("file", legacySelected.toAbsolutePath().normalize().toString());
        remembered.setProperty("sha256", OriginalResources.sha256(baseB));
        Path selection = game.resolve(".thaumacontinuum-cache/selection.properties");
        Files.createDirectories(selection.getParent());
        try (var out = Files.newOutputStream(selection)) { remembered.store(out, null); }

        var target = target(addonBytes);
        Path migrated = OriginalResources.directory(game);
        assertEquals(game.toAbsolutePath().normalize().resolve("thaumacont"), migrated);
        assertTrue(Files.notExists(legacy));
        assertArrayEquals(addonBytes, Files.readAllBytes(migrated.resolve("Example-1.7.10.jar")));
        assertEquals("friend", Files.readString(migrated.resolve("friends.txt")));
        assertEquals("user", Files.readString(migrated.resolve("my-assets/keep")));

        LegacyResourceCleanup.unused(game, List.of(target));
        assertTrue(Files.notExists(migrated.resolve("removedaddon_1_7_10")));
        var task = new OriginalArchiveTask(game, target);
        try (var local = task.local()) {
            assertNotNull(local);
            assertEquals("", local.apply());
        }
        assertTrue(Files.notExists(migrated.resolve("example_1_7_10")));

        var scan = OriginalResourceSelection.scan(game, Map.of("assets/thaumacontinuum/icon.png", IMAGE),
                Set.of(OriginalResources.sha256(baseA), OriginalResources.sha256(baseB)));
        assertEquals(migrated.resolve("b.jar"), scan.automatic().file());
    }

    @Test void existingLegacyAndCurrentDirectoriesMergeSafelyWithoutLosingConflictingFiles() throws Exception {
        Path legacy = Files.createDirectories(game.resolve("thaumcraft"));
        Path current = Files.createDirectories(game.resolve("thaumacont"));
        Files.writeString(legacy.resolve("only-legacy.jar"), "moved");
        Files.writeString(legacy.resolve("duplicate.jar"), "same-bytes");
        Files.writeString(current.resolve("duplicate.jar"), "same-bytes");
        Files.writeString(legacy.resolve("conflict.jar"), "legacy-bytes");
        Files.writeString(current.resolve("conflict.jar"), "current-bytes");
        Files.writeString(Files.createDirectories(legacy.resolve("sub")).resolve("note.txt"), "nested");

        assertEquals(current.toAbsolutePath().normalize(), OriginalResources.directory(game));
        assertEquals("moved", Files.readString(current.resolve("only-legacy.jar")));
        assertTrue(Files.notExists(legacy.resolve("only-legacy.jar")));
        assertEquals("same-bytes", Files.readString(current.resolve("duplicate.jar")));
        assertTrue(Files.notExists(legacy.resolve("duplicate.jar")));
        assertEquals("nested", Files.readString(current.resolve("sub/note.txt")));
        assertTrue(Files.notExists(legacy.resolve("sub")));
        assertEquals("current-bytes", Files.readString(current.resolve("conflict.jar")));
        assertEquals("legacy-bytes", Files.readString(legacy.resolve("conflict.jar")));
    }

    @Test void linkedLegacyDirectoryOrSubtreeIsNeverFollowedDuringMigration() throws Exception {
        Path external = Files.createDirectories(game.resolve("outside-storage"));
        Files.writeString(external.resolve("secret.jar"), "outside");
        Path legacyLink = game.resolve("thaumcraft");
        if (System.getProperty("os.name").startsWith("Windows")) {
            var process = new ProcessBuilder("cmd", "/c", "mklink", "/J", legacyLink.toString(), external.toString()).redirectErrorStream(true).start();
            assertEquals(0, process.waitFor(), new String(process.getInputStream().readAllBytes()));
        } else {
            Files.createSymbolicLink(legacyLink, external);
        }
        try {
            Path resolved = OriginalResources.directory(game);
            assertEquals(game.toAbsolutePath().normalize().resolve("thaumacont"), resolved);
            assertTrue(Files.notExists(resolved.resolve("secret.jar")));
            assertEquals("outside", Files.readString(external.resolve("secret.jar")));
        } finally {
            Files.deleteIfExists(legacyLink);
        }
    }
}
