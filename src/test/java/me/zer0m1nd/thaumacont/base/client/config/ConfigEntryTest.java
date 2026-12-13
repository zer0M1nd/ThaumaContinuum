package me.zer0m1nd.thaumacont.base.client.config;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConfigEntryTest {
    private enum Mode { FIRST, SECOND, DISABLED }

    @Test void unloadedSchemaPreservesPathSegmentsAndEveryTypedLeaf() {
        var builder = new ForgeConfigSpec.Builder();
        builder.define(List.of("section", "key.with.dot"), true);
        builder.defineInRange("nested.integer", 2, 1, 5);
        builder.defineInRange("nested.long", 2L, 1L, Long.MAX_VALUE);
        builder.defineInRange("nested.ratio", 0.5, 0.0, 1.0);
        builder.defineEnum("mode", Mode.FIRST, List.of(Mode.FIRST, Mode.SECOND));
        builder.defineListAllowEmpty("names", List.of("oak"), v -> v instanceof String);
        builder.define("text", "default");
        var entries = ConfigEntry.all(builder.build());
        assertEquals(7, entries.size());
        var byKey = entries.stream().collect(java.util.stream.Collectors.toMap(ConfigEntry::key, e -> e));
        assertEquals(List.of("section", "key.with.dot"), byKey.get("section.key.with.dot").path());
        assertEquals(false, byKey.get("section.key.with.dot").parse("false"));
        assertEquals(9007199254740993L, byKey.get("nested.long").parse("9007199254740993"));
        assertThrows(IllegalArgumentException.class, () -> byKey.get("nested.integer").parse("6"));
        assertThrows(IllegalArgumentException.class, () -> byKey.get("nested.ratio").parse("NaN"));
        assertEquals(List.of("FIRST", "SECOND"), byKey.get("mode").choices());
        assertEquals(Mode.SECOND, byKey.get("mode").parse("second"));
        var names = byKey.get("names");
        var escaped = List.of("comma, inside", "quote \" and backslash \\");
        assertEquals(escaped, names.parse(names.display(escaped)));
        assertEquals(List.of(), names.parse("[]"));
        assertThrows(IllegalArgumentException.class, () -> names.parse("[1]"));
        assertThrows(IllegalArgumentException.class, () -> names.parse("[]\nextra = true"));
        assertEquals("  leading and trailing  ", byKey.get("text").parse("  leading and trailing  "));
    }
}
