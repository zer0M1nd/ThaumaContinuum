package me.zer0m1nd.thaumacont.base.resources;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Actual network and original archives; no writes to a player instance. */
@EnabledIfEnvironmentVariable(named="THAUMACONTINUUM_LIVE_DOWNLOAD_TEST",matches="true")
class OriginalResourceDownloadLiveTest {
    @TempDir Path game;
    @Test void allInstalledAddonOriginalsDownloadRepairAndReuse() throws Exception {
        var targets=new ArrayList<OriginalResourceDownloads.Target>();
        targets.add(new OriginalResourceDownloads.Target("thaumacontinuum","Thaumcraft","Thaumcraft",OriginalResources.REFERENCE_SHA256,
            "https://www.curseforge.com/minecraft/mc-mods/thaumcraft/files/2227552",OriginalResources.mappings(),true,false));
        try(var modules=Files.list(Path.of("../Addons"))) {
            for(var module:modules.filter(Files::isDirectory).toList())for(String tree:List.of("src/main/resources/data","src/generated/resources/data")) {
                var root=module.resolve(tree);if(!Files.isDirectory(root))continue;
                try(var namespaces=Files.list(root)) {
                    for(var namespace:namespaces.filter(Files::isDirectory).toList()) {
                        var declaration=namespace.resolve("thaumacontinuum/original_resources.json");
                        if(Files.isRegularFile(declaration))targets.addAll(OriginalDownloadTargets.addons(namespace.getFileName().toString(),declaration));
                    }
                }
            }
        }
        var identities = targets.stream().map(t -> t.legacyModId() + "@" + t.minecraftVersion()).collect(java.util.stream.Collectors.toSet());
        assertTrue(identities.containsAll(Set.of("Thaumcraft@1.7.10", "thaumcraft@1.12.2")));
        assertEquals(identities.size(), OriginalResourceDownloads.grouped(targets).size());
        var results=ArchiveDownloadFixture.obtainMissing(game,targets,System.out::println,CurseForgeDownload::fetch);
        // Browser-only sources have no automatic links. Exercise the real drop path
        // against pinned local references instead of counting them as network results.
        var manual = new ArrayList<OriginalResourceDownloads.Target>();
        for (var target : OriginalResourceDownloads.grouped(targets)) {
            if (new OriginalArchiveTask(game, target).item().links().isEmpty()) {
                assertFalse(target.sources().manualPages().isEmpty(), target.name());
                manual.add(target);
            }
        }
        assertEquals(identities.size(), results.size() + manual.size());
        if (!manual.isEmpty()) {
            var refs = new HashMap<String, Path>();
            try (var jars = Files.walk(Path.of("../../References"))) {
                for (var jar : jars.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".jar")).toList()) {
                    if (Files.size(jar) <= OriginalResources.MAX_JAR_BYTES)
                        refs.putIfAbsent(OriginalResources.archiveHash(jar), jar);
                    if (manual.stream().allMatch(t -> refs.containsKey(t.sha256()))) break;
                }
            }
            for (var target : manual) {
                var jar = refs.get(target.sha256());
                assertNotNull(jar, target.name());
                var task = new OriginalArchiveTask(game, target);
                var drop = new me.zer0m1nd.thaumacont.base.download.DownloadQueue.DroppedFile(
                        jar, Files.size(jar), target.sha256(), "");
                try (var supplied = task.dropped(drop)) {
                    assertNotNull(supplied, target.name());
                    assertEquals("", supplied.apply(), target.name());
                }
                assertEquals(target.sha256(), target.read(task.archivePath(target.sha256())).sha256());
            }
        }
        for(var result:results){assertEquals("",result.failure(),result.owner());assertTrue(Files.isRegularFile(result.downloaded()));}
        assertTrue(ArchiveDownloadFixture.obtainMissing(game,targets,t->{},(u,p)->fail("Intact resources avoid network")).isEmpty());
        var tc6 = OriginalResourceDownloads.grouped(targets).stream()
                .filter(target -> "thaumcraft".equals(target.legacyModId()) && "1.12.2".equals(target.minecraftVersion()))
                .findFirst().orElseThrow();
        Path archive = new OriginalArchiveTask(game, tc6).archivePath(tc6.sha256());
        assertEquals(tc6.sha256(), OriginalResources.archiveHash(archive));
        Files.writeString(archive, "damaged original JAR");
        var repaired = ArchiveDownloadFixture.obtainMissing(game, targets, System.out::println, CurseForgeDownload::fetch);
        assertEquals(1, repaired.size());
        assertEquals("", repaired.get(0).failure());
        assertEquals(archive, repaired.get(0).downloaded());
        assertEquals(tc6.sha256(), tc6.read(archive).sha256());
        try(var files=Files.list(game.resolve("thaumacont"))){assertTrue(files.allMatch(p->p.toString().endsWith(".jar")));}
    }
}
