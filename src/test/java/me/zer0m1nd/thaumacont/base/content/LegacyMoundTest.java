package me.zer0m1nd.thaumacont.base.content;

import java.util.EnumMap;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LegacyMoundTest {
    @Test void proceduralVoxelsGenerateAll2441UniqueCoordinatesAndExactMaterialCounts() {
        var voxels = LegacyMound.voxels();
        assertEquals(2441, voxels.size());
        var coords = new HashSet<>();
        var counts = new EnumMap<LegacyMound.Material, Integer>(LegacyMound.Material.class);
        for (var v : voxels) {
            assertTrue(coords.add(v.offset()), "Duplicate offset: " + v.offset());
            assertTrue(v.offset().getX() >= 0 && v.offset().getX() <= 18);
            assertTrue(v.offset().getY() >= 0 && v.offset().getY() <= 15);
            assertTrue(v.offset().getZ() >= 0 && v.offset().getZ() <= 18);
            counts.merge(v.material(), 1, Integer::sum);
        }
        assertEquals(774, counts.get(LegacyMound.Material.AIR));
        assertEquals(727, counts.get(LegacyMound.Material.COBBLE));
        assertEquals(345, counts.get(LegacyMound.Material.DIRT));
        assertEquals(315, counts.get(LegacyMound.Material.GRASS_BLOCK));
        assertEquals(114, counts.get(LegacyMound.Material.MOSSY));
        assertEquals(100, counts.get(LegacyMound.Material.TALL_GRASS));
        assertEquals(4, counts.get(LegacyMound.Material.LADDER_EAST));
        assertEquals(2, counts.get(LegacyMound.Material.BARS));
        assertEquals(1, counts.get(LegacyMound.Material.CHISELED_BRICK));
    }
}
