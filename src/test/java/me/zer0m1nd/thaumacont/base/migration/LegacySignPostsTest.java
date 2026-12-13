package me.zer0m1nd.thaumacont.base.migration;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LegacySignPostsTest {
    private static ResourceLocation post(String owner, String wood) {
        return new ResourceLocation("supplementaries", owner + "/sign_post_" + wood);
    }

    @Test void mapsTheFiveGeneratedItemsAndRecipesInOneDirection() {
        Map.of(post("thaumcraft", "greatwood"), post("thaumacontinuum", "greatwood"),
               post("thaumcraft", "silverwood"), post("thaumacontinuum", "silverwood"),
               post("forbidden_magic", "taint"), post("thaumacont_forbidden", "taint"),
               post("taintedmagic", "warpwood"), post("thaumacont_tainted", "warpwood"),
               post("thaumicbases", "ender"), post("thaumacont_bases", "ender"))
            .forEach((oldId, newId) -> {
                assertEquals(newId, LegacySignPosts.replacement(oldId));
                assertNull(LegacySignPosts.replacement(newId));
            });
    }

    @Test void otherModsAndSimilarThirdPartyPathsAreUnchanged() {
        assertNull(LegacySignPosts.replacement(new ResourceLocation("pneumaticcraft:thaumcraft_upgrade")));
        assertNull(LegacySignPosts.replacement(new ResourceLocation("example:thaumcraft/sign_post_silverwood")));
        assertNull(LegacySignPosts.replacement(new ResourceLocation("supplementaries:thaumcraft/other_silverwood")));
        assertNull(LegacySignPosts.replacement(post("thaumcraft", "oak")));
        assertNull(LegacySignPosts.replacement(null));
    }

    @Test void holderLookupsPreferExactDefinitionsAndRequireRegisteredItems() {
        var oldId = post("thaumcraft", "silverwood");
        var newId = post("thaumacontinuum", "silverwood");
        var items = new ResourceLocation("minecraft:item");
        var blocks = new ResourceLocation("minecraft:block");
        Object original = new Object();
        Object current = new Object();
        assertSame(original, LegacySignPosts.findReference(items, Map.of(oldId, original, newId, current), oldId));
        assertSame(current, LegacySignPosts.findReference(items, Map.of(newId, current), oldId));
        assertNull(LegacySignPosts.findReference(items, Map.of(), oldId));
        assertNull(LegacySignPosts.findReference(blocks, Map.of(newId, current), oldId));
    }
}
