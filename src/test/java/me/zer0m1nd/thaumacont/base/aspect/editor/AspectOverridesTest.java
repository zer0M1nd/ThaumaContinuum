package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import static org.junit.jupiter.api.Assertions.*;

class AspectOverridesTest {
    final AspectCatalog catalog=new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
    private static JsonElement file(int priority,int rank,String... rows){
        var root=new JsonObject();root.addProperty("format",1);root.addProperty("priority",priority);root.addProperty("_tc4_rank",rank);
        root.addProperty("_tc4_pack","pack"+rank);var entries=new JsonArray();
        for(String row:rows)entries.add(JsonParser.parseString(row));root.add("entries",entries);return root;
    }

    @Test void specificityThenPackPriorityThenPackRankAndDeltasAffectFinalValues(){
        var errors=new ArrayList<String>();
        var rules=AspectOverrides.read(Map.of("a:x",file(20,2,
                "{target:'item_tag:minecraft:test',set:{aer:9},add:{terra:9}}",
                "{target:'item:minecraft:potion',set:{aer:5}}",
                "{target:'item:minecraft:potion',remove:['ignis']}"),
                "a:y",file(1,1,"{target:'item:minecraft:potion',nbt:{Potion:'minecraft:healing'},set:{aer:2,ignis:3},add:{terra:10000}}"),
                "a:z",file(20,3,"{target:'item:minecraft:potion',set:{aer:4}}")),catalog,(k,id)->true,errors::add);
        var nbt=new CompoundTag();nbt.putString("Potion","minecraft:healing");nbt.putString("unused","x");
        var match=rules.match("item","minecraft:potion",t->true,nbt);
        var actual=AspectOverrides.apply(match,()->{throw new AssertionError("exact override must bypass inference");},catalog).orElseThrow();
        assertEquals(Map.of("aer",2,"terra",10000),EditorDefinitions.values(actual));
        assertEquals(Set.of("Potion"),rules.projectedNbt("minecraft:potion",nbt).getAllKeys());
        assertEquals(Map.of("aer",4,"terra",9),EditorDefinitions.values(AspectOverrides.apply(rules.match("item","minecraft:potion",t->true,null),Optional::empty,catalog).orElseThrow()));
        assertTrue(errors.isEmpty());
    }

    @Test void oppositeDeltasAreSummedBeforeClamping() {
        var rules=AspectOverrides.read(Map.of("pack:test",file(0,0,
                "{target:'item:minecraft:diamond',set:{aer:9000}}",
                "{target:'item:minecraft:diamond',add:{aer:6000,terra:-8}}",
                "{target:'item:minecraft:diamond',add:{aer:-7000,terra:10}}")),catalog,(k,id)->true,fail->fail(fail));
        assertEquals(Map.of("aer",8000,"terra",2),EditorDefinitions.values(AspectOverrides.apply(
                rules.match("item","minecraft:diamond",tag->false,null),Optional::empty,catalog).orElseThrow()));
    }

    @Test void invalidPatchesKeepLastGoodRuleAndDoNotDiscardNeighbors(){
        var errors=new ArrayList<String>();
        var rules=AspectOverrides.read(Map.of("pack:low",file(0,0,
                "{id:'set',target:'entity_tag:minecraft:skeletons',set:{aer:3}}",
                "{id:'gone',target:'entity:minecraft:pig',set:{terra:4}}"),
                "pack:high",file(0,1,
                "{id:'set',patch:true,set:{aer:5}}",
                "{id:'set',patch:true,set:{missing_aspect:2}}",
                "{id:'gone',remove:true}",
                "{target:'entity:minecraft:cow',set:{}}",
                "{target:'item:minecraft:diamond',add:{aer:-50,terra:2}}")),catalog,(k,id)->true,errors::add);
        assertEquals(1,errors.size());assertTrue(errors.get(0).contains("pack:high set"));
        assertEquals(5,AspectOverrides.apply(rules.match("entity","minecraft:skeleton",t->true,null),Optional::empty,catalog).orElseThrow().amount(catalog.require("aer")));
        assertTrue(AspectOverrides.apply(rules.match("entity","minecraft:pig",t->false,null),Optional::empty,catalog).isEmpty());
        assertTrue(AspectOverrides.apply(rules.match("entity","minecraft:cow",t->false,null),Optional::empty,catalog).orElseThrow().isEmpty());
        assertEquals(Map.of("terra",2),EditorDefinitions.values(AspectOverrides.apply(rules.match("item","minecraft:diamond",t->false,null),
                ()->Optional.of(new AspectAmounts().add(catalog.require("aer"),4)),catalog).orElseThrow()));
    }
}
