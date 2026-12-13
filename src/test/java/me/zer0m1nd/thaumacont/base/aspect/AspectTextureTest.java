package me.zer0m1nd.thaumacont.base.aspect;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AspectTextureTest {
    @Test void legacyNamesAddonNamespacesAndExplicitIconsResolve() {
        assertEquals("thaumacontinuum:textures/aspects/aer.png", aspect("aer", null).texture().toString());
        assertEquals("thaumacont_forbidden:textures/aspects/gula.png", aspect("thaumacont_forbidden:gula", null).texture().toString());
        assertEquals("example:textures/custom/hunger.png", aspect("thaumacont_forbidden:gula", "example:textures/custom/hunger.png").texture().toString());
    }
    private Aspect aspect(String tag, String icon) { return new Aspect(tag, 0xffffff, List.of(), "f", 1, icon); }
}
