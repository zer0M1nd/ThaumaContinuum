package me.zer0m1nd.thaumacont.base.migration;

import java.util.Arrays;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.aspect.LegacyAspect;
import me.zer0m1nd.thaumacont.base.research.KnowledgeNbt;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;
import org.junit.jupiter.api.Test;
import static me.zer0m1nd.thaumacont.base.research.PlayerKnowledge.ScanKind.*;
import static me.zer0m1nd.thaumacont.base.research.PlayerKnowledge.ScanMode.*;
import static org.junit.jupiter.api.Assertions.*;

class ScanKeyMigrationTest {
    @Test void oldStandardAndEnhancedScansSurviveSaveAndReload() {
        var catalog = new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
        var old = new PlayerKnowledge(catalog);
        // The 4.3.13 and 4.4 item aspect tables register these with no legacy metadata mapping.
        old.rememberScan(OBJECT, "@420073677");
        old.rememberScan(OBJECT, "#-1372043320");
        old.rememberScan(OBJECT, "@modern:item:technomancy:other_item");
        var restored = KnowledgeNbt.read(KnowledgeNbt.write(old), catalog).knowledge();
        assertEquals(954386028, ScanKeyMigration.registryHash("thaumacontinuum:greatwood_wood", ":-1"));
        assertEquals(1807755321, ScanKeyMigration.registryHash("thaumacont_technomancy:quantum_jar", ":-1"));
        assertFalse(restored.canScan(OBJECT, "954386028", THAUMOMETER));
        assertTrue(restored.canScan(OBJECT, "954386028", ENHANCED));
        assertFalse(restored.canScan(OBJECT, "1807755321", THAUMOMETER));
        assertFalse(restored.canScan(OBJECT, "1807755321", ENHANCED));
        assertTrue(restored.canScan(ENTITY, "1807755321", THAUMOMETER));
        assertTrue(restored.scanned(OBJECT, "modern:item:thaumacont_technomancy:other_item"));
        assertTrue(restored.scannedKeys(OBJECT).contains("#-1372043320"));
    }

    @Test void matchedNbtRulesKeepTheirOwnIdentity() {
        String suffix = ":nbt:{id:\"thaumacontinuum:air_shard\"}:bonus:";
        int current = ScanKeyMigration.registryHash("minecraft:bundle", suffix);
        int former = "minecraft:bundle:nbt:{id:\"thaumcraft:air_shard\"}:bonus:".hashCode();
        assertEquals(Integer.toString(former), ScanKeyMigration.formerHash(Integer.toString(current)));
        assertNull(ScanKeyMigration.formerHash(Integer.toString(ScanKeyMigration.registryHash("minecraft:bundle", ":-1"))));
    }
}
