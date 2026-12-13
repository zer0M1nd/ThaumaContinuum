package me.zer0m1nd.thaumacont.base.api.wands.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlacementShapesTest {
    @Test void lineStopsBeforeThePlayerOnAllSixFaces() {
        var origin = new BlockPos(-3, 10, -5);
        for (var face : Direction.values()) {
            assertEquals(java.util.List.of(origin.relative(face)), PlacementShapes.single(origin, face));
            var player = Vec3.atCenterOf(origin.relative(face, 6));
            var line = PlacementShapes.towardSelf(origin, face, player, 16);
            assertEquals(5, line.size());
            for (int i = 0; i < line.size(); i++) assertEquals(origin.relative(face, i + 1), line.get(i));
            assertTrue(PlacementShapes.towardSelf(origin, face, Vec3.atCenterOf(origin), 16).isEmpty());
            assertTrue(PlacementShapes.towardSelf(origin, face, player, 0).isEmpty());
            assertTrue(PlacementShapes.towardSelf(origin, face, player, 3).size() <= 3);
        }
    }
}
