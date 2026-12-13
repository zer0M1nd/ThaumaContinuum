package me.zer0m1nd.thaumacont.base.data;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DefinitionAliasTest {
    @Test void exactLegacyDeclarationAllowsMigrationWithoutOpeningTheWholeNamespace() {
        var aliases = Set.of("thaumacont_omniverse:restored_rod");
        assertDoesNotThrow(() -> AddonDefinitions.validateNamespace("thaumacont_futures", "thaumacont_futures:new_rod", aliases));
        assertDoesNotThrow(() -> AddonDefinitions.validateNamespace("thaumacont_futures", "thaumacont_omniverse:restored_rod", aliases));
        assertThrows(IllegalArgumentException.class, () -> AddonDefinitions.validateNamespace("thaumacont_futures", "thaumacont_omniverse:other_rod", aliases));
    }
    @Test void declarationCannotClaimCoreOrVanillaDefinitions() {
        for (var id : Set.of("thaumacontinuum:greatwood", "minecraft:stick", "INVALID ID"))
            assertThrows(IllegalArgumentException.class, () -> AddonDefinitions.validateNamespace("thaumacont_futures", id, Set.of(id)));
    }
}
