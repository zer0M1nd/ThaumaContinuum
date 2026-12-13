package me.zer0m1nd.thaumacont.base.resources;

import com.electronwill.nightconfig.core.Config;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraftforge.fml.loading.moddiscovery.NightConfigWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LegacyModLogoTest {
    @TempDir Path game;
    private static final byte[] PNG = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aTRsAAAAASUVORK5CYII=");

    private static byte[] archive(String path, String declaration, boolean listWrapper) throws Exception {
        try (var out = new ByteArrayOutputStream(); var zip = new ZipOutputStream(out)) {
            String rows = """
                    [{"modid":"Other","mcversion":"1.7.10","logoFile":"different.png"},
                     {"modid":"Example","mcversion":"1.7.10","logoFile":"%s"}]
                    """.formatted(declaration);
            String metadata = listWrapper ? "{\"modList\":" + rows + "}" : rows;
            for (var entry : Map.of("mcmod.info",metadata.getBytes(StandardCharsets.UTF_8),path,PNG,"assets/example/data.txt",new byte[]{42}).entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey())); zip.write(entry.getValue()); zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        }
    }

    private static Optional<LegacyModLogo.Logo> logo(byte[] bytes,String id) throws java.io.IOException {
        try (var zip=new org.apache.commons.compress.archivers.zip.ZipFile(new org.apache.commons.compress.utils.SeekableInMemoryByteChannel(bytes))) {
            return LegacyModLogo.find(zip,id);
        }
    }

    @Test void readsOnlyTheMatchingModAndPreservesRootAndLegacyAbsolutePaths() throws Exception {
        for (String path : List.of("ExampleLogo.PNG", "assets/old/Logo.png")) {
            for (boolean wrapped : List.of(false,true)) {
                var bytes = archive(path,wrapped ? "/" + path : path,wrapped);
                assertArrayEquals(PNG,logo(bytes,"Example").orElseThrow().bytes());
                assertTrue(logo(bytes,"Other").isEmpty());
            }
        }
    }

    @Test void coreAndAddonsWithResearchIconsKeepTheirPackagedLogos() {
        var config = Config.inMemory();
        var declaration = new NightConfigWrapper(config);
        assertTrue(LegacyModLogo.usesPrimarySource("thaumacont_futures", declaration));
        config.set("logoFile", "research.png");
        assertFalse(LegacyModLogo.usesPrimarySource("thaumacontinuum", declaration));
        assertFalse(LegacyModLogo.usesPrimarySource("thaumacont_omniverse", declaration));
        assertFalse(LegacyModLogo.usesPrimarySource("thaumacont_futures", declaration));
        assertTrue(LegacyModLogo.usesPrimarySource("thaumacont_automagy", declaration));
    }

    @Test void missingOrUnsafeLogoIsOptional() throws Exception {
        for (String path : List.of("", "missing.png", "../foreign.png", "//host/file.png", "file:C:/outside.png")) {
            assertTrue(logo(archive("foreign.png",path,false),"Example").isEmpty(),path);
        }
    }

    @Test void artworkAndGameplayReadFromTheSameJarOffline() throws Exception {
        var bytes=archive("logo.png","/logo.png",true);
        var target=new OriginalResourceDownloads.Target("addon","Example","Example",OriginalResources.sha256(bytes),
                "https://mediafilez.forgecdn.net/files/2227/552/example.jar",Map.of("assets/addon/data.txt","assets/example/data.txt"),false,false);
        Path root=Files.createDirectories(game.resolve("thaumacont"));
        Path jar=Files.write(root.resolve("example.jar"),bytes);
        var snapshot=target.read(jar);
        assertEquals("logo.png",snapshot.logoEntry());
        assertArrayEquals(PNG,snapshot.resources().get(LegacyModLogo.CACHE_FILE));
        assertArrayEquals(new byte[]{42},snapshot.resources().get("assets/example/data.txt"));
        assertTrue(ArchiveDownloadFixture.obtainMissing(game,List.of(target),t->{},(u,p)->fail()).isEmpty());
        try (var children=Files.list(root)){assertEquals(List.of(jar),children.toList());}
    }

    @Test void severalModsInOneModernJarKeepTheirSeparateArchiveLogos() throws Exception {
        Path modern=Files.createDirectories(game.resolve("modern"));
        Files.writeString(modern.resolve("pack.mcmeta"),"modern metadata");
        var original=cpw.mods.jarhandling.SecureJar.from(modern);
        byte[] a=archive("icons/one.png","icons/one.png",false), b=archive("two.png","two.png",false);
        var logos=new LinkedHashMap<String,ForgeModLogos.Logo>();
        for (var entry : Map.of("first.png",a,"second.png",b).entrySet()) {
            Path jar=Files.write(game.resolve(entry.getKey()+".jar"),entry.getValue());
            var data=OriginalResources.read(jar,Map.of(),"Example","1.7.10",false);
            logos.put(entry.getKey(),ForgeModLogos.Logo.from(data));
        }
        try (var view=new ForgeModLogos.LogoResources(original,logos)) {
            for (String key : logos.keySet()) {
                assertArrayEquals(PNG,Files.readAllBytes(view.getPath(key)));
                assertArrayEquals(PNG,Files.readAllBytes(view.getRootPath().resolve(key)));
            }
            assertEquals("modern metadata",Files.readString(view.getRootPath().resolve("pack.mcmeta")));
            assertFalse(Files.exists(view.getRootPath().resolve("mcmod.info")));
            assertFalse(Files.exists(view.getRootPath().resolve("assets/example/data.txt")));
        } finally { original.getRootPath().getFileSystem().close(); }
    }
}
