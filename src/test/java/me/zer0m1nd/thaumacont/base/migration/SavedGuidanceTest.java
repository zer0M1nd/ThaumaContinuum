package me.zer0m1nd.thaumacont.base.migration;

import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.*;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key;
import me.zer0m1nd.thaumacont.base.research.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SavedGuidanceTest {
    private static ResearchRequirementData.Entry row(String owner, ResearchRequirements.Kind kind, String key, String nbt) {
        var stack = kind == ResearchRequirements.Kind.ITEM
                ? Optional.of(new ResearchDefinition.Stack(new Key(key,0),1,false,Optional.ofNullable(nbt),Optional.empty()))
                : Optional.<ResearchDefinition.Stack>empty();
        return new ResearchRequirementData.Entry(new ResearchRequirements.Requirement(kind,key,stack,false),List.of(),List.of(),"",owner);
    }
    private static void check(String owner, String nextOwner, ResearchRequirements.Kind kind, String key, String nextKey, String nbt) {
        var old=row(owner,kind,key,nbt);var modern=row(nextOwner,kind,nextKey,nbt);
        String expected=ResearchGuidance.id(modern);
        assertEquals(expected,SavedGuidance.condition(ResearchGuidance.id(old)));
        assertEquals(expected,SavedGuidance.condition(expected));
        assertEquals(ResearchRequirements.id(modern.requirement()),SavedGuidance.condition(ResearchRequirements.id(old.requirement())));
    }
    @Test void paidClueMatchesTheActualGameKeyAfterRenamingOwnerAndRequirement() {
        check("automagy:GOLEMINHIBITOR","thaumacont_automagy:GOLEMINHIBITOR",ResearchRequirements.Kind.ITEM,
                "automagy:entropy_crystal_brain","thaumacont_automagy:entropy_crystal_brain",null);
        check("forgottenrelics:DiscordTome","thaumacont_relics:DiscordTome",ResearchRequirements.Kind.SPECIAL,
                "clue/forgottenrelics:DiscordTome","clue/thaumacont_relics:DiscordTome",null);
        check("warptheory:WARPPAPER","thaumacont_warp:WARPPAPER",ResearchRequirements.Kind.ASPECT,"sensus","sensus",null);
        check("unused","unused",ResearchRequirements.Kind.RESEARCH,"thaumicdyes:TD.CRIMSON","thaumacont_dyes:TD.CRIMSON",null);
    }
    @Test void ownerUsesUtf16AndTheItemDescriptorRemainsLiteral() {
        // Modern research keys are ASCII. Keep an opaque third-party owner intact while
        // finding the adjoining valid item ID at its Java UTF-16 offset.
        check("thirdparty:书📖","thirdparty:书📖",ResearchRequirements.Kind.ITEM,
                "automagy:entropy_crystal_brain","thaumacont_automagy:entropy_crystal_brain",
                "{display:{Name:'automagy:entropy_crystal_brain'}}");
    }
    @Test void unknownFormatsAndUnrelatedFieldsSurvive() {
        for (String s:List.of("v2:999999999999999:automagy:item","v2:20:automagy:bad","v2:-1:ITEM:automagy:item",
                "v2:0:FUTURE:automagy:item","v3:3:automagy:item"))
            assertEquals(s,SavedGuidance.condition(s));
        String marker="v2:23:automagy:GOLEMINHIBITORITEM:automagy:entropy_crystal_brain[0,,]";
        var root=new CompoundTag();var data=new CompoundTag();var player=new CompoundTag();var knowledge=new CompoundTag();
        var players=new ListTag();var clues=new ListTag();var entry=new CompoundTag();
        entry.putString("key","automagy:XPSTONE");entry.putString("condition",marker);
        root.put("data",data);data.put("players",players);players.add(player);player.put("knowledge",knowledge);
        knowledge.put("guidance",clues);clues.add(entry);root.putString("CustomName",marker);
        var changed=(CompoundTag)SavedGuidance.knowledge(root);
        assertEquals(marker,root.getString("CustomName"));assertEquals(marker,entry.getString("condition"));
        assertEquals(marker,changed.getString("CustomName"));
        var actual=changed.getCompound("data").getList("players",10).getCompound(0).getCompound("knowledge").getList("guidance",10).getCompound(0);
        assertEquals("thaumacont_automagy:XPSTONE",actual.getString("key"));
        assertEquals("v2:34:thaumacont_automagy:GOLEMINHIBITORITEM:thaumacont_automagy:entropy_crystal_brain[0,,]",actual.getString("condition"));
    }
    @Test void recognizesPreviouslyTranslatedOwnerWithStaleLength() {
        String s="v2:23:thaumacont_automagy:GOLEMINHIBITORITEM:thaumacont_automagy:entropy_crystal_brain[0,,]";
        assertEquals("v2:34:"+s.substring(6),SavedGuidance.condition(s));
    }
}
