package me.zer0m1nd.thaumacont.base.migration;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LegacyScriptNamesTest {
    @Test void previousRecipeFunctionsAreAvailableWithoutAddingOldKeysToEnumeration() {
        var raw=new HashMap<String,Integer>();
        raw.put("thaumacontinuum",1);raw.put("thaumacontinuum:arcane",2);raw.put("third_party:arcane",3);
        var functions=new LegacyRecipeFunctions<>(raw);
        assertTrue(functions.containsKey("thaumcraft"));
        assertEquals(1,functions.get("thaumcraft"));
        assertEquals(2,functions.get("thaumcraft:arcane"));
        functions.put("thaumcraft:arcane",4);
        assertEquals(4,raw.get("thaumacontinuum:arcane"));
        assertEquals(Set.of("thaumacontinuum","thaumacontinuum:arcane","third_party:arcane"),functions.keySet());
        assertNull(functions.get("thaumcraft_unrelated"));
        assertEquals(3,functions.get("third_party:arcane"));
    }

    private LiteralArgumentBuilder<Integer> literal(String name) { return LiteralArgumentBuilder.literal(name); }
    @Test void previousCommandRootsPreservePermissionsSubcommandsAndExistingOwners() throws Exception {
        var dispatcher=new CommandDispatcher<Integer>();
        dispatcher.register(literal("thaumacontinuum").requires(n->n>=2).executes(ctx->7)
                .then(literal("inspect").requires(n->n>=3).executes(ctx->9)));
        dispatcher.register(literal("thaumacont_emt_outputs").executes(ctx->11));
        dispatcher.register(literal("thaumacont_automagy").executes(ctx->1));
        dispatcher.register(literal("automagy").executes(ctx->12));
        LegacyCommandRoots.registerAliases(dispatcher);
        LegacyCommandRoots.registerAliases(dispatcher);
        assertEquals(7,dispatcher.execute("thaumcraft",2));
        assertEquals(9,dispatcher.execute("thaumcraft inspect",3));
        assertThrows(CommandSyntaxException.class,()->dispatcher.execute("thaumcraft",1));
        assertThrows(CommandSyntaxException.class,()->dispatcher.execute("thaumcraft inspect",2));
        assertEquals(11,dispatcher.execute("emt_outputs",0));
        assertEquals(12,dispatcher.execute("automagy",0));
    }
}
