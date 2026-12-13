package me.zer0m1nd.thaumacont.base.migration;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LanguageKeyMigrationTest {
    @Test void translatesModulePrefixesAtComponentBoundaries() {
        String north = "thaumacont_futures.sky.stars_north";
        assertEquals(north, SeriesNamespaces.languageKey("me.zer0m1nd.thaumacont.futures.sky.stars_north"));
        assertEquals(north, SeriesNamespaces.languageKey("thaumicfutures.sky.stars_north"));
        assertEquals(north, SeriesNamespaces.languageKey(north));
        assertEquals("item.thaumacontinuum.discovery", SeriesNamespaces.languageKey("item.me.zer0m1nd.thaumacont.base.discovery"));
        assertEquals("tc.research_name.thaumacont_exploration:TXTALLOW", SeriesNamespaces.languageKey("tc.research_name.thaumicexploration:TXTALLOW"));
        assertEquals("evernight_origin.celestial.sun", SeriesNamespaces.languageKey("me.zer0m1nd.thaumacont.origin.celestial.sun"));
        assertEquals("other.thaumcraft_extra.name", SeriesNamespaces.languageKey("other.thaumcraft_extra.name"));
    }
}
