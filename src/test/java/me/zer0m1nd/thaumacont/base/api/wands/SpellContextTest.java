package me.zer0m1nd.thaumacont.base.api.wands;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpellContextTest {
    @Test void exceptionRestoresNestedAndOuterContexts() {
        var outer = new SpellContext(1.5, 2, true, false);
        var inner = new SpellContext(100, 100, true, true);
        try (var ignored = SpellContext.open(outer)) {
            assertSame(outer, SpellContext.current());
            assertThrows(IllegalStateException.class, () -> {
                try (var nested = SpellContext.open(inner)) {
                    assertSame(inner, SpellContext.current());
                    assertEquals(5, inner.virtualPotency());
                    throw new IllegalStateException();
                }
            });
            assertSame(outer, SpellContext.current());
            assertEquals(2, outer.virtualPotency());
        }
        assertSame(SpellContext.DEFAULT, SpellContext.current());
    }
}
