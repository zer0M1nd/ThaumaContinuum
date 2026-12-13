package me.zer0m1nd.thaumacont.base.resources;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OriginalResourceDownloadsTest {
    @TempDir Path game;
    static final String A="assets/example/a.png",B="assets/example/b.png";
    private byte[] jar(String version) throws IOException {
        return jar(version,"Example");
    }
    private byte[] jar(String version,String modId) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(bytes)) {
            for(var e:Map.of("mcmod.info","[{\"modid\":\""+modId+"\",\"mcversion\":\""+version+"\"}]",A,"first",B,"second",A+".mcmeta","{}","example/Main.class","never retained","assets/unused/file.txt","unused").entrySet()) {
                var entry=new ZipEntry(e.getKey());entry.setTime(0);zip.putNextEntry(entry);zip.write(e.getValue().getBytes());zip.closeEntry();
            }
        }return bytes.toByteArray();
    }
    private OriginalResourceDownloads.Target target(byte[] data,String owner,String version,String resource) {
        return new OriginalResourceDownloads.Target(owner,"Example","Example",OriginalResources.sha256(data),
            "https://mediafilez.forgecdn.net/files/2227/552/Thaumcraft-1.7.10-4.2.3.5.jar",Map.of("assets/"+owner+"/image.png",resource),false,false,version);
    }
    @Test void qualifiedLegacyIdentityAndArbitraryJarNameWorkOffline() throws Exception {
        String id="example.qualified";
        byte[] data=jar("1.7.10",id);
        var target=new OriginalResourceDownloads.Target("example_addon","QualifiedExample",id,OriginalResources.sha256(data),
            "https://mediafilez.forgecdn.net/files/1000/100/QualifiedExample-1.7.10.jar",Map.of("assets/example_addon/a.png",A),false,false,"1.7.10");
        Path root=Files.createDirectories(game.resolve("thaumacont"));
        Path file=Files.write(root.resolve("player supplied.JAR"),data);
        assertTrue(ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},(u,p)->fail()).isEmpty());
        assertArrayEquals(data,Files.readAllBytes(file));
        assertEquals("first",new String(target.read(file).resources().get(A)));
        assertEquals(List.of(file),OriginalResources.candidates(root));
        assertNotEquals(OriginalResourceDownloads.archiveId(id,"1.7.10"),OriginalResourceDownloads.archiveId("example_qualified","1.7.10"));
        for(String invalid:List.of("..","../x","x/../y","x\\y","x..y",".x","x.","C:x"))
            assertThrows(IllegalArgumentException.class,()->OriginalResourceDownloads.archiveId(invalid,"1.7.10"));
    }
    @Test void downloadPublishesTheExactArchiveOnlyOnApply() throws Exception {
        byte[] data=jar("1.7.10");
        var target=target(data,"example","1.7.10",A);
        var task=new OriginalArchiveTask(game,target);
        Path root=game.resolve("thaumacont");
        try (var cancelled=task.prepareDownload(task.item().links().get(0),p->Files.write(p,data))) {
            assertTrue(OriginalResources.candidates(root).isEmpty());
        }
        try(var files=Files.list(root)){assertEquals(0,files.count());}
        try(var prepared=task.prepareDownload(task.item().links().get(0),p->Files.write(p,data))) { prepared.apply(); }
        Path archive=task.archivePath(target.sha256());
        assertArrayEquals(data,Files.readAllBytes(archive));
        try(var files=Files.list(root)){assertEquals(List.of(archive),files.toList());}
        assertTrue(target.read(archive).resources().containsKey(A + ".mcmeta"));
        assertFalse(target.read(archive).resources().containsKey("example/Main.class"));
        assertFalse(target.read(archive).resources().containsKey(B));
    }
    @Test void sharedArchiveSatisfiesBothOwnersWithOneTransfer() throws Exception {
        var data=jar("1.7.10");var first=target(data,"one","1.7.10",A);var second=target(data,"two","1.7.10",B);var calls=new AtomicInteger();
        var result=ArchiveDownloadFixture.obtainMissing(game,List.of(first,second),t->{},(u,p)->{calls.incrementAndGet();Files.write(p,data);});
        assertEquals(1,calls.get());assertEquals("",result.get(0).failure());var directory=result.get(0).downloaded();
        assertNotNull(first.read(directory));assertNotNull(second.read(directory));assertEquals(1,OriginalResources.candidates(directory.getParent()).size());
    }
    @Test void removedAndCorruptedArchivesAreDownloadedAgain() throws Exception {
        var data=jar("1.7.10");var target=target(data,"example","1.7.10",A);var calls=new AtomicInteger();
        ArchiveDownloadFixture.Transfer transfer=(u,p)->{calls.incrementAndGet();Files.write(p,data);};
        Path archive=ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},transfer).get(0).downloaded();
        Files.delete(archive);
        assertEquals("",ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},transfer).get(0).failure());
        Files.writeString(archive,"damage");
        assertThrows(IOException.class,()->target.read(archive));
        assertEquals("",ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},transfer).get(0).failure());
        assertEquals(3,calls.get());assertArrayEquals(data,Files.readAllBytes(archive));
    }
    @Test void cdnFailureFallsBackToMirrorAndInvalidDownloadsNeverBecomeResources() throws Exception {
        var data=jar("1.7.10");var target=target(data,"example","1.7.10",A);var urls=new ArrayList<java.net.URI>();
        var result=ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},(u,p)->{
            urls.add(u);if(u.getHost().endsWith("forgecdn.net"))throw new IOException("Direct connection failed");Files.write(p,data);
        }).get(0);
        assertEquals("",result.failure());assertEquals(2,urls.size());assertEquals("mod.mcimirror.top",urls.get(1).getHost());
        Files.delete(result.downloaded());
        var failed=ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},(u,p)->Files.writeString(p,"<html>challenge</html>")).get(0);
        assertNull(failed.downloaded());assertFalse(failed.failure().isBlank());
        try(var files=Files.list(game.resolve("thaumacont"))){assertTrue(files.noneMatch(p->p.toString().endsWith(".jar")||p.toString().endsWith(".part")));}
    }
    @Test void hashMismatchFailsEveryMirrorWithoutInstallingOrCaching() throws Exception {
        var data=jar("1.7.10");var target=target(jar("1.12.2"),"example","1.7.10",A);
        var result=ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},(u,p)->Files.write(p,data)).get(0);
        assertTrue(result.failure().contains("SHA-256"));assertNull(result.downloaded());
        try (var files=Files.list(game.resolve("thaumacont"))) { assertEquals(0,files.count()); }
    }
    @Test void automaticSourcesArePinnedIndividuallyAndBrowserOnlyVariantsCanBeDropped() throws Exception {
        byte[] a=jar("1.7.10");
        var bytes=new ByteArrayOutputStream(); bytes.write(a); bytes.write(42); byte[] b=bytes.toByteArray();
        String first="https://mediafilez.forgecdn.net/files/1000/100/a.jar", second="https://mediafilez.forgecdn.net/files/1000/200/b.jar";
        String browser="https://www.mcmod.cn/download/123.html";
        var data=com.google.gson.JsonParser.parseString("""
            {"name":"Example","legacy_modid":"Example","sha256":"%s","downloads":["%s",{"url":"%s","sha256":"%s"}],
             "manual_downloads":[{"url":"%s","sha256":"%s"}],"mapping":{"assets/example/image.png":"%s"}}
            """.formatted(OriginalResources.sha256(a),first,second,OriginalResources.sha256(b),browser,OriginalResources.sha256(b),A)).getAsJsonObject();
        Path declaration=Files.writeString(game.resolve("declaration.json"),data.toString());
        var target=OriginalDownloadTargets.addons("example",declaration).get(0);
        var task=new OriginalArchiveTask(game,target);
        assertFalse(task.item().links().contains(java.net.URI.create(browser)));
        assertEquals(List.of(java.net.URI.create(browser)),task.item().manualLinks().stream().map(me.zer0m1nd.thaumacont.base.download.ManualLink::url).toList());
        assertThrows(IOException.class,()->task.prepareDownload(java.net.URI.create(first),p->Files.write(p,b)));
        try(var prepared=task.prepareDownload(java.net.URI.create(second),p->Files.write(p,b))) { prepared.apply(); }
        assertNotNull(task.local());
        Path drop=Files.write(game.resolve("external.jar"),b);
        try(var supplied=task.dropped(new me.zer0m1nd.thaumacont.base.download.DownloadQueue.DroppedFile(drop,b.length,OriginalResources.sha256(b),""))) { supplied.apply(); }
        assertArrayEquals(b,Files.readAllBytes(drop));
    }

    @Test void directJarSourceRejectsIncorrectBytesBeforeInstall() throws Exception {
        var direct = java.net.URI.create("https://mediafilez.forgecdn.net/files/1000/100/a.jar");
        var reference = new OriginalResourceDownloads.Target("example","Example","Example",OriginalResources.sha256(jar("1.12.2")),
                direct.toString(),Map.of("assets/example/image.png",A),false,false);
        var task = new OriginalArchiveTask(game, reference);
        var different = jar("1.7.10");
        var failure = assertThrows(IOException.class, () -> task.prepareDownload(
                direct, file -> Files.write(file, different)));
        assertTrue(failure.getMessage().contains("SHA-256"));
        try (var remaining = Files.list(game.resolve("thaumacont"))) {
            assertEquals(0, remaining.count());
        }
    }
    @Test void unknownLocalArchiveIsNotInstalledAndWrongDropIsIgnored() throws Exception {
        var data=jar("1.7.10");var target=target(jar("1.12.2"),"example","1.7.10",A);
        Files.createDirectories(game.resolve("thaumacont"));
        Path file=Files.write(game.resolve("thaumacont/manual.jar"),data);
        var task=new OriginalArchiveTask(game,target);
        assertNull(task.local());
        assertNull(task.dropped(new me.zer0m1nd.thaumacont.base.download.DownloadQueue.DroppedFile(file,data.length,OriginalResources.sha256(data),"")));
        assertTrue(Files.isRegularFile(file));
    }
    @Test void minecraftVersionsAreSeparateAndForeignFilesArePreserved() throws Exception {
        var old=jar("1.7.10");var newer=jar("1.12.2");var targets=List.of(target(old,"example","1.7.10",A),target(newer,"example6","1.12.2",A));
        Path root=Files.createDirectories(game.resolve("thaumacont"));
        Path first=Files.write(root.resolve("old.jar"),old),second=Files.write(root.resolve("new.jar"),newer);
        Files.writeString(root.resolve("example_1_7_10"),"user file");
        assertTrue(ArchiveDownloadFixture.obtainMissing(game,targets,t->{},(u,p)->fail()).isEmpty());
        assertNotNull(targets.get(0).read(first));assertNotNull(targets.get(1).read(second));
        assertThrows(IOException.class,()->targets.get(1).read(second.resolveSibling("old.jar")));
        assertEquals("user file",Files.readString(root.resolve("example_1_7_10")));
    }
    @Test void directoryRequirementsAndNewOwnersReuseTheCompleteJar() throws Exception {
        var data=jar("1.7.10");var first=target(data,"example","1.7.10",A);
        ArchiveDownloadFixture.obtainMissing(game,List.of(first),t->{},(u,p)->Files.write(p,data));
        var all=new OriginalResourceDownloads.Target(first.owner(),first.name(),first.legacyModId(),first.sha256(),first.page(),first.mapping(),false,false,first.minecraftVersion(),first.downloads(),List.of("assets/example/"));
        var second=target(data,"new_addon","1.7.10",B);var calls=new AtomicInteger();
        var result=ArchiveDownloadFixture.obtainMissing(game,List.of(all,second),t->{},(u,p)->{calls.incrementAndGet();Files.write(p,data);});
        assertEquals(0,calls.get());assertTrue(result.isEmpty());
        var path=new OriginalArchiveTask(game,first).archivePath(first.sha256());
        assertTrue(all.read(path).resources().keySet().containsAll(List.of(A,B,A+".mcmeta")));
        assertNotNull(second.read(path));
    }
}
