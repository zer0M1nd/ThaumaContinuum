package me.zer0m1nd.thaumacont.base.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Client-only adjustments after the standard first-person wand pose, before drawing the item. */
public final class WandHandTransforms {
    private static final ExtensionRegistry<Transform> TRANSFORMS = new ExtensionRegistry<>();

    private WandHandTransforms() {}

    @FunctionalInterface
    public interface Transform {
        /** Change the current pose in place. Do not change stack depth or mutate the item. */
        void apply(PoseStack pose, HumanoidArm arm, ItemStack stack);
    }

    /** Register once during client setup. Higher priorities run first, then namespaced ID order. */
    public static void register(String id, int priority, Transform transform) {
        TRANSFORMS.register(id, priority, transform);
    }

    public static void apply(PoseStack pose, HumanoidArm arm, ItemStack stack) {
        var transforms = TRANSFORMS.entries();
        for (int i = 0; i < transforms.size(); ++i) {
            transforms.get(i).value().apply(pose, arm, stack);
        }
    }
}
