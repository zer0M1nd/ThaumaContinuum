package me.zer0m1nd.thaumacont.base.aspect.item;

import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.aspect.entity.*;
import me.zer0m1nd.thaumacont.base.network.InventoryAspectsReply;
import me.zer0m1nd.thaumacont.base.research.InventoryAspectDisplay;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;
import me.zer0m1nd.thaumacont.base.research.ScanRules;
import static org.junit.jupiter.api.Assertions.*;

class IntrinsicExtraAspectTest {
    private final AspectCatalog catalog = new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
    private final StackAspectBonuses bonuses = new StackAspectBonuses(catalog);

    @Test void storedAspectsAndEnchantmentsAreExtraWhileBaseAndEquipmentAreIntrinsic() {
        var base = new AspectAmounts().add(catalog.require("metallum"), 4).add(catalog.require("telum"), 3);
        var contained = new AspectAmounts().add(catalog.require("ignis"), 8);
        var enchantments = List.of(
                new StackAspectBonuses.EnchantmentContribution("telum", (short) 5),
                new StackAspectBonuses.EnchantmentContribution("terra", (short) 3)
        );
        var split = bonuses.split(base, contained, null, enchantments);
        assertEquals(4, split.intrinsic().amount(catalog.require("metallum")));
        assertEquals(3, split.intrinsic().amount(catalog.require("telum")));
        assertEquals(0, split.intrinsic().amount(catalog.require("ignis")));
        assertEquals(0, split.intrinsic().amount(catalog.require("praecantatio")));
        assertEquals(0, split.extra().amount(catalog.require("metallum")));
        assertEquals(2, split.extra().amount(catalog.require("telum")));
        assertEquals(8, split.extra().amount(catalog.require("ignis")));
        assertEquals(3, split.extra().amount(catalog.require("terra")));
        assertEquals(8, split.extra().amount(catalog.require("praecantatio")));
        assertEquals(bonuses.apply(base, contained, null, enchantments).view(), split.total().view());
    }

    @Test void phialAndEtherealEssenceAndJarSeparateIntrinsicFromStored() {
        // Phial: intrinsic empty, stored ignis: 8 -> extra only
        var phial = bonuses.split(new AspectAmounts(), new AspectAmounts().add(catalog.require("ignis"), 8), null, List.of());
        assertTrue(phial.intrinsic().isEmpty());
        assertEquals(8, phial.extra().amount(catalog.require("ignis")));
        assertEquals(8, phial.total().amount(catalog.require("ignis")));

        // Ethereal Essence of Auram: intrinsic auram: 2, stored auram: 2 -> 2+2
        var wisp = bonuses.split(new AspectAmounts().add(catalog.require("auram"), 2),
                new AspectAmounts().add(catalog.require("auram"), 2), null, List.of());
        assertEquals(2, wisp.intrinsic().amount(catalog.require("auram")));
        assertEquals(2, wisp.extra().amount(catalog.require("auram")));
        assertEquals(4, wisp.total().amount(catalog.require("auram")));

        // Jar of Vitreus 64: intrinsic vitreus: 5, arbor: 1; stored vitreus: 64 -> scan gets only 5 vitreus, 1 arbor
        var jar = bonuses.split(new AspectAmounts().add(catalog.require("vitreus"), 5).add(catalog.require("arbor"), 1),
                new AspectAmounts().add(catalog.require("vitreus"), 64), null, List.of());
        var knowledge = new PlayerKnowledge(catalog);
        catalog.all().forEach(knowledge::discover);
        var scanResult = ScanRules.apply(knowledge, catalog, PlayerKnowledge.ScanKind.OBJECT, "jar_id",
                PlayerKnowledge.ScanMode.THAUMOMETER, jar.intrinsic(), 100);
        assertTrue(scanResult.succeeded());
        assertEquals(5, knowledge.poolAmount(catalog.require("vitreus")));
        assertEquals(1, knowledge.poolAmount(catalog.require("arbor")));
    }

    @Test void inventoryDisplayEncodesIntrinsicOnlyExtraOnlyAndCombinedIcons() {
        var knowledge = new PlayerKnowledge(catalog);
        catalog.all().forEach(knowledge::discover);
        knowledge.rememberScan(PlayerKnowledge.ScanKind.OBJECT, "@test");
        var intrinsic = new AspectAmounts().add(catalog.require("metallum"), 4).add(catalog.require("telum"), 3);
        var extra = new AspectAmounts().add(catalog.require("telum"), 2).add(catalog.require("praecantatio"), 8);
        var icons = InventoryAspectDisplay.present("test", intrinsic, extra, knowledge);
        assertEquals(List.of(
                new InventoryAspectDisplay.Icon("praecantatio", 0, 8),
                new InventoryAspectDisplay.Icon("telum", 3, 2),
                new InventoryAspectDisplay.Icon("metallum", 4, 0)
        ), icons);

        // Pure extra item (e.g. filled phial) still displays extra aspects once scanned
        var phialIcons = InventoryAspectDisplay.present("test", new AspectAmounts(),
                new AspectAmounts().add(catalog.require("ignis"), 8), knowledge);
        assertEquals(List.of(new InventoryAspectDisplay.Icon("ignis", 0, 8)), phialIcons);

        // Network round-trip preserves extra amounts
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var reply = new InventoryAspectsReply(7, icons);
            reply.encode(buf);
            assertEquals(reply, InventoryAspectsReply.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test void optionalEntityJsonFiltersMissingEntitiesAndSupportsCompactObjects() {
        var json = JsonParser.parseString("""
                {
                  "format": 1,
                  "optional": true,
                  "entries": [
                    {"entity": "minecraft:pig", "aspects": {"bestia": 3, "victus": 2}},
                    {"entity": "minecraft:pig", "aspects": {"absent:aspect": 1}},
                    {"entity": "missing_mod:ghost", "aspects": {"spiritus": 4}}
                  ]
                }
                """);
        var tables = EntityAspectJson.tablesKnown(List.of(json), catalog, id -> id.equals("minecraft:pig"));
        assertEquals(1, tables.rules().size());
        assertEquals("minecraft:pig", tables.rules().get(0).entity());
        var resolver = new EntityAspectResolver(tables, catalog, new EntityAspectContributions(List.of(), catalog));
        var pig = resolver.resolve(new EntityFacts("minecraft:pig", null, false, false, false, false, false)).orElseThrow();
        assertEquals(3, pig.aspects().amount(catalog.require("bestia")));
        assertEquals(2, pig.aspects().amount(catalog.require("victus")));
    }
}
