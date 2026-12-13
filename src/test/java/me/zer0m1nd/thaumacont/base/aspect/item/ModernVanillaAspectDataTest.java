package me.zer0m1nd.thaumacont.base.aspect.item;

import java.util.*;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.aspect.entity.*;
import static org.junit.jupiter.api.Assertions.*;

class ModernVanillaAspectDataTest {
    private JsonElement data(String kind,String name) throws Exception {
        return resource("/data/thaumacontinuum/"+kind+"/"+name+".json");
    }
    @Test void bundledTablesPreserveQuantitiesAndKeepEntityFramesOutOfBlocks() throws Exception {
        var catalog=new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
        var blocks=BlockScanMapping.decode(data("block_scan_targets","modern_vanilla"));assertEquals(549,blocks.rules().size());
        // Scan mappings remain valid even when an item now uses its original aspect table.
        assertTrue(blocks.resolve("minecraft:cherry_log",Map.of("axis","x")).isPresent());
        for(var frame:List.of("minecraft:item_frame","minecraft:glow_item_frame")) assertTrue(blocks.resolve(frame,Map.of()).isEmpty());
        assertTrue(explicit().contains("minecraft:glow_item_frame"));
        var entities=EntityAspectJson.decode(data("entity_aspects","modern_vanilla"));assertEquals(43,entities.size());
        assertEquals(43,new EntityAspectResolver(entities,catalog).ruleCount());
    }

    @Test void originalChestAndModernItemsCoexistInMaterializedTable() throws Exception {
        var catalog=new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
        var direct=new ItemAspectResolver(List.of(),catalog);
        var recipes=me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectJson.decode(resource("/data/thaumacontinuum/recipe_aspect_inputs/legacy.json"));
        var aliases=resource("/data/thaumacontinuum/legacy_item_mappings/vanilla.json").getAsJsonObject();
        var keys=new LinkedHashMap<String,me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key>();
        for(var value:aliases.getAsJsonArray("items")) {
            var row=value.getAsJsonObject();
            keys.put(row.get("item").getAsString(),new me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key(row.get("legacy_item").getAsString(),row.get("metadata").getAsInt()));
        }
        var groups=new LinkedHashMap<me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key,Integer>();
        for(var value:aliases.getAsJsonArray("groups")) {
            var row=value.getAsJsonObject();
            groups.put(new me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key(row.get("item").getAsString(),row.get("metadata").getAsInt()),row.getAsJsonArray("group").get(0).getAsInt());
        }
        var identity=new LegacyItemIdentity(keys,groups,recipes);
        var session=new ItemBaseAspectSession(identity,recipes,catalog,direct,(id,tag)->true);
        var chest=session.base("minecraft:chest").orElseThrow();
        assertEquals(Map.of(catalog.require("arbor"),6,catalog.require("vacuos"),4),chest.view());
        assertTrue(explicit().contains("minecraft:cherry_log"),"Modern item retained in complete table");
        assertEquals(Map.of(catalog.require("arbor"),6,catalog.require("vacuos"),4),explicit().resolve("minecraft:chest",t->true).orElseThrow().view());
    }

    private ItemAspectResolver explicit() throws Exception {return new ItemAspectResolver(ItemAspectJson.decode(resource("/data/thaumacontinuum/item_aspects/explicit.json")),new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList()));}

    private JsonElement resource(String path) throws Exception {
        try(var reader=new java.io.InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(path),path),java.nio.charset.StandardCharsets.UTF_8)) {return JsonParser.parseReader(reader);}
    }
}
