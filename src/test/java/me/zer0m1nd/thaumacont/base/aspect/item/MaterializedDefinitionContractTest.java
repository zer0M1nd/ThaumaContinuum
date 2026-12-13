package me.zer0m1nd.thaumacont.base.aspect.item;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaterializedDefinitionContractTest {
    @Test void lustContributionsRemainConditionalRatherThanLeakingIntoTheDefaultTable() throws Exception {
        Path root=Path.of("../Addons/ForbiddenMagic/src/main/resources");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(root));
        var base=ItemAspectJson.decode(JsonParser.parseString(Files.readString(root.resolve("data/thaumacont_forbidden/item_aspects/explicit.json"))));
        assertTrue(base.stream().flatMap(r->r.aspects().stream()).noneMatch(q->q.aspect().equals("thaumacont_forbidden:luxuria")));
        var conditional=ItemAspectJson.decode(JsonParser.parseString(Files.readString(root.resolve("optional_packs/lust/data/thaumacont_forbidden/item_aspects/zzzz_lust.json"))));
        var coreLust=ItemAspectJson.decode(JsonParser.parseString(Files.readString(Path.of("src/main/resources/optional_packs/forbidden_lust/data/thaumacontinuum/item_aspects/forbidden_lust.json"))));
        assertEquals(Set.of("minecraft:lead","minecraft:saddle"),coreLust.stream().flatMap(r->r.items().stream()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of("thaumacont_forbidden:lust_shard","thaumacont_forbidden:riding_crop"),conditional.stream().flatMap(r->r.items().stream()).collect(java.util.stream.Collectors.toSet()));
        assertTrue(conditional.stream().allMatch(r->r.aspects().size()==1&&r.aspects().get(0).aspect().equals("thaumacont_forbidden:luxuria")));
    }
    @Test void vanillaCopperCompatibilityRetainsItsModGates() throws Exception {
        var file = Path.of("src/main/resources/data/thaumacontinuum/item_aspects/vanilla_integrations.json");
        var json = JsonParser.parseString(Files.readString(file));
        var catalog = me.zer0m1nd.thaumacont.base.aspect.AspectDefinitions.bundled();
        assertTrue(ItemAspectJson.decodeKnown(json, catalog, id -> id.equals("minecraft:copper_ingot"), mod -> false).isEmpty());
        var enabled = ItemAspectJson.decodeKnown(json, catalog, id -> id.equals("minecraft:copper_ingot"), "mekanism"::equals);
        assertEquals(1, enabled.size());
        assertEquals(3, enabled.get(0).amounts(catalog).amount(catalog.require("metallum")));
    }

    @Test void bundledDataNeverRestoresGeneratedOrBonusDefinitions() throws Exception {
        var projects=new ArrayList<Path>();projects.add(Path.of("."));
        for(String addon:List.of("ThaumicTinkerer","ForbiddenMagic","ThaumicEnergistics","ThaumicHorizons","ThaumicBases","Automagy")) {
            Path p=Path.of("../Addons",addon);if(Files.isDirectory(p))projects.add(p);
        }
        int tables=0,entries=0;
        for(var project:projects)for(String source:List.of("main","generated")){
            Path root=project.resolve("src/"+source+"/resources");if(!Files.isDirectory(root))continue;
            try(var files=Files.walk(root)){
                for(var file:files.filter(p->p.toString().endsWith(".json")&&List.of("item_aspects","item_bonus_aspects").contains(p.getParent().getFileName().toString())).toList()){
                    var json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();tables++;
                    if(file.getParent().getFileName().toString().equals("item_bonus_aspects"))assertTrue(json.getAsJsonArray("entries").isEmpty(),file.toString());
                    assertFalse(json.has("generated")&&json.get("generated").getAsBoolean(),file.toString());
                    for(var rule:ItemAspectJson.decode(json)){assertFalse(rule.generated(),file.toString());entries++;}
                }
            }
        }
        assertTrue(tables>4);assertTrue(entries>1500);
    }
}
