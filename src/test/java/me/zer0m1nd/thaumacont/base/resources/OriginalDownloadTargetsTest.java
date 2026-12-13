package me.zer0m1nd.thaumacont.base.resources;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class OriginalDownloadTargetsTest {
    @Test void allLocalAddonDeclarationsDecodeAndValidateAgainstLocalReferenceArchives() throws Exception {
        Path addonsRoot = Path.of("../Addons");
        Path refsRoot = Path.of("../../References");
        assumeTrue(Files.isDirectory(addonsRoot) && Files.isDirectory(refsRoot), "Local workspace addons and reference archives required");
        var archiveBySha = new HashMap<String, Path>();
        try (var walk = Files.walk(refsRoot)) {
            for (Path p : walk.filter(f -> Files.isRegularFile(f) && f.toString().toLowerCase(Locale.ROOT).endsWith(".jar")).toList()) {
                if (Files.size(p) <= OriginalResources.MAX_JAR_BYTES) {
                    archiveBySha.putIfAbsent(OriginalResources.sha256(Files.readAllBytes(p)), p);
                }
            }
        }
        int checkedDeclarations = 0;
        int validatedSnapshots = 0;
        try (var modules = Files.list(addonsRoot)) {
            for (Path module : modules.filter(Files::isDirectory).sorted().toList()) {
                if (module.getFileName().toString().equals("ExtraScepterStaff")) continue;
                for (String tree : List.of("src/main/resources/data", "src/generated/resources/data")) {
                    Path dataRoot = module.resolve(tree);
                    if (!Files.isDirectory(dataRoot)) continue;
                    try (var namespaces = Files.list(dataRoot)) {
                        for (Path ns : namespaces.filter(Files::isDirectory).sorted().toList()) {
                            Path declaration = ns.resolve("thaumacontinuum/original_resources.json");
                            if (!Files.isRegularFile(declaration)) continue;
                            checkedDeclarations++;
                            var targets = OriginalDownloadTargets.addons(ns.getFileName().toString(), declaration);
                            assertFalse(targets.isEmpty(), declaration.toString());
                            for (var target : targets) {
                                assertFalse(target.sources().manualPages().isEmpty(), target.name());
                                if (!target.downloads().isEmpty()) {
                                    var attempts = CurseForgeDownload.attempts(target.downloads());
                                    if (!target.downloads().stream().allMatch(u -> u.endsWith(".html")))
                                        assertFalse(attempts.isEmpty(), target.name() + " " + target.downloads());
                                }
                                Path refJar = archiveBySha.get(target.sha256());
                                if (refJar != null) {
                                    var snapshot = target.read(refJar);
                                    assertEquals(target.sha256(), snapshot.sha256(), target.name());
                                    assertTrue(snapshot.resources().keySet().stream().noneMatch(k -> k.endsWith(".class")), target.name());
                                    validatedSnapshots++;
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checkedDeclarations >= 20, "Checked addon declarations: " + checkedDeclarations);
        assertTrue(validatedSnapshots >= 20, "Validated reference snapshots: " + validatedSnapshots);
    }
}
