package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import me.zer0m1nd.thaumacont.base.content.AuraNodeBlockEntity;
import me.zer0m1nd.thaumacont.base.content.TCItems;

public  class AuraNodeRenderer implements BlockEntityRenderer<AuraNodeBlockEntity> {
    public AuraNodeRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(AuraNodeBlockEntity node, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        me.zer0m1nd.thaumacont.base.api.client.DeviceRendering.render(new me.zer0m1nd.thaumacont.base.api.client.DeviceRendering.Context<>(node,partial,pose,buffers,light,overlay),()->renderDefault(node,partial,pose,buffers,light,overlay));
    }
    private void renderDefault(AuraNodeBlockEntity node, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var viewer = Minecraft.getInstance().getCameraEntity(); boolean visible = false; double distance = 64;
        if (viewer instanceof Player player) {
            visible = me.zer0m1nd.thaumacont.base.content.RevealingGear.visible(player,true);
            if (!visible && (player.getMainHandItem().is(TCItems.THAUMOMETER.get()) || player.isUsingItem() && player.getUseItem().is(TCItems.THAUMOMETER.get()))) {
                var offset = Vec3.atCenterOf(node.getBlockPos()).subtract(viewer.getEyePosition(partial));
                visible = offset.lengthSqr() < 1e-8 || viewer.getViewVector(partial).dot(offset.normalize()) > Math.cos(.44); distance = 48;
            }
        }
        RevealedNodePass.enqueue(node,pose,distance,visible);
        NodeDrainBeam.render(node, partial, pose, buffers);
    }

    static void registerEntityCullingCompatibility() {
        if (!ModList.get().isLoaded("entityculling")) return;
        try {
            var api = Class.forName("dev.tr7zw.entityculling.EntityCullingModBase");
            var instance = api.getField("instance").get(null);
            if (instance == null) {
                LogUtils.getLogger().warn("Entity Culling is unavailable for aura node rendering");
                return;
            }
            // Let the renderer decide whether the viewer can see a node behind blocks.
            // This predicate also runs on the culling worker, so it only inspects the type.
            Function<BlockEntity, Boolean> node =
                    blockEntity -> blockEntity instanceof AuraNodeBlockEntity;
            api.getMethod("addDynamicBlockEntityWhitelist", Function.class).invoke(instance, node);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Unable to register aura nodes with Entity Culling", e);
        }
    }
}
