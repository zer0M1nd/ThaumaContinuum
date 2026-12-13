package me.zer0m1nd.thaumacont.base.aspect.entity;
import java.util.*;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import static org.junit.jupiter.api.Assertions.*;
class GolemAspectSelectionTest {
    @Test void materialSpecificAddonDefinitionCannotOverrideAnOrdinaryGolem(){
        var catalog=new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
        var base=new EntityAspectRule("thaumacontinuum:golem","Thaumcraft.Golem",EntityAspectRule.Variant.ANY,"",List.of(new EntityAspectRule.Quantity("humanus",4)));
        var addon=new EntityAspectRule("thaumacontinuum:golem","ThaumicHorizons.GolemTH",EntityAspectRule.Variant.ANY,"",List.of(new EntityAspectRule.Quantity("aer",2)),"thaumacont_horizons:material/rock");
        var rules=EntityAspectJson.decode(EntityAspectJson.encode(List.of(base,addon)));
        var resolver=new EntityAspectResolver(rules,catalog);
        var normal=new EntityFacts("thaumacontinuum:golem",null,false,false,false,false,false,-1,"WOOD");
        var animated=new EntityFacts("thaumacontinuum:golem",null,false,false,false,false,false,-1,"thaumacont_horizons:material/rock");
        assertEquals(4,resolver.resolve(normal).orElseThrow().aspects().amount(catalog.require("humanus")));
        assertEquals(2,resolver.resolve(animated).orElseThrow().aspects().amount(catalog.require("aer")));
        assertTrue(resolver.resolve(animated).orElseThrow().legacyIdentity().startsWith("ThaumicHorizons.GolemTH"));
    }
}
