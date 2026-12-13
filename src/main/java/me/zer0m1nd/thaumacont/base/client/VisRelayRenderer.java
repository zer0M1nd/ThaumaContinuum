package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.content.ShardType;
import me.zer0m1nd.thaumacont.base.content.TCItems;
import me.zer0m1nd.thaumacont.base.content.VisRelayBlockEntity;

public class VisRelayRenderer<T extends VisRelayBlockEntity> implements BlockEntityRenderer<T> {
    private static final ResourceLocation MODEL = ResourceLocation.parse("thaumacontinuum:models/vis_relay.obj");
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("thaumacontinuum:textures/models/vis_relay.png");
    private static final ResourceLocation CHARGER_SUPPORT = ResourceLocation.parse("thaumacontinuum:block/charger_support");
    private static final RenderType RELAY_RT = RenderType.entityTranslucent(TEXTURE);
    private static final RenderType CUTOUT_ATLAS = RenderType.entityCutout(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
    private static final ShardType[] SHARDS = ShardType.values();
    private static GroupedObjMesh mesh;
    private static BlockEntityWithoutLevelRenderer itemRenderer;
    public VisRelayRenderer(BlockEntityRendererProvider.Context context) {}
    public static void reload(ResourceManager resources) { mesh = null; }
    @Override public void render(T relay, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        me.zer0m1nd.thaumacont.base.api.client.DeviceRendering.render(new me.zer0m1nd.thaumacont.base.api.client.DeviceRendering.Context<>(relay,partial,pose,buffers,light,overlay),()->renderDefault(relay,partial,pose,buffers,light,overlay));
    }
    private void renderDefault(T relay, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var viewer = Minecraft.getInstance().getCameraEntity(); float ticks = (viewer == null ? 0 : viewer.tickCount) + partial;
        int crystalLight = (relay.displayedParentPoint() == null ? 0 : 50) + (int) (150 * (Math.sin(ticks / 2) * .05 + .95));
        renderModel(relay.charger(), relay.orientation(), relay.attunement(), crystalLight, pose, buffers, light, overlay);
        if(relay instanceof me.zer0m1nd.thaumacont.base.content.WorkbenchChargerBlockEntity charger&&charger.extendedSupport()) {
            var mc=Minecraft.getInstance();var support=mc.getModelManager().getModel(CHARGER_SUPPORT);
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(CUTOUT_ATLAS),null,support,1,1,1,light,overlay);
        }
        VisRelayBeam.render(relay, ticks, pose, buffers);
    }
    // VisRelayBlockEntity.getRenderBoundingBox() already expands to include displayedParentPoint(),
    // so normal frustum culling safely preserves beams whose endpoint enters the frustum.
    @Override public boolean shouldRenderOffScreen(T relay) { return false; }
    private static void renderModel(boolean charger, Direction direction, int color, int crystalLight, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (mesh == null) try (var stream = Minecraft.getInstance().getResourceManager().getResourceOrThrow(MODEL).open()) {
            mesh = GroupedObjMesh.read(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (java.io.IOException error) { throw new IllegalStateException("Unable to load vis relay mesh", error); }
        var out = buffers.getBuffer(RELAY_RT);
        pose.pushPose(); pose.translate(.5, .5, .5);
        switch (charger ? Direction.DOWN : direction) {
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
            case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            default -> {}
        }
        pose.mulPose(Axis.XP.rotationDegrees(180)); pose.mulPose(Axis.ZP.rotationDegrees(45));
        draw("RingFloat", pose, out, light, overlay, 1, 1, 1);
        if (charger) {
            pose.pushPose(); pose.mulPose(Axis.XP.rotationDegrees(180)); pose.translate(0, 0, .5);
            for (int i = 0; i < 4; i++) { draw("Support", pose, out, light, overlay, 1, 1, 1); pose.mulPose(Axis.ZP.rotationDegrees(90)); }
            pose.popPose();
        } else {
            pose.pushPose(); pose.scale(.75f, .75f, .75f); pose.translate(0, 0, -.16);
            draw("RingBase", pose, out, light, overlay, 1, 1, 1); pose.popPose();
        }
        int rgb = color >= 0 && color < 6 ? SHARDS[color].tint() : 0xffffff;
        float divisor = color >= 0 ? 200f : 255f;
        draw("Crystal", pose, out, crystalLight, overlay, Math.min(1, (rgb >> 16 & 255) / divisor), Math.min(1, (rgb >> 8 & 255) / divisor), Math.min(1, (rgb & 255) / divisor));
        pose.popPose();
    }
    private static void draw(String group, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer out, int light, int overlay, float red, float green, float blue) {
        mesh.drawGroup(group, pose, out, light, overlay, red, green, blue);
    }
    public static BlockEntityWithoutLevelRenderer itemRenderer() {
        if (itemRenderer == null) itemRenderer = new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()) {
            @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
                boolean charger = stack.is(TCItems.WORKBENCH_CHARGER.get());
                pose.pushPose();
                if (!charger) { pose.translate(.5, .5, .5); pose.scale(1.5f, 1.5f, 1.5f); pose.translate(-.5, -.25, -.5); }
                renderModel(charger, Direction.UP, -1, 150, pose, buffers, light, overlay);
                pose.popPose();
            }
        };
        return itemRenderer;
    }
}
