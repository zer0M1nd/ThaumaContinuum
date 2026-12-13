package me.zer0m1nd.thaumacont.base.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.HumanoidArm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WandHandTransformsTest {
    @Test void composesInPriorityThenIdOrderWithoutChangingStackDepth() {
        var pose = new PoseStack();
        var order = new ArrayList<String>();
        for (var id : List.of("b", "a", "first")) {
            WandHandTransforms.register("test:" + id, id.equals("first") ? 10 : 0, (current, arm, stack) -> {
                if (current != pose) return;
                assertEquals(HumanoidArm.LEFT, arm);
                order.add(id);
                if (id.equals("a")) current.scale(1, 1.14f, 1);
            });
        }
        assertThrows(IllegalArgumentException.class, () ->
                WandHandTransforms.register("test:a", 0, (current, arm, stack) -> {}));
        pose.scale(.4f, .4f, .4f);
        WandHandTransforms.apply(pose, HumanoidArm.LEFT, null);
        assertEquals(List.of("first", "a", "b"), order);
        assertTrue(pose.clear());
        assertEquals(.4f * 1.14f, pose.last().pose().m11(), 1e-6f);
        assertEquals(.4f, pose.last().pose().m00(), 1e-6f);
        assertEquals(.4f, pose.last().pose().m22(), 1e-6f);
    }
}
