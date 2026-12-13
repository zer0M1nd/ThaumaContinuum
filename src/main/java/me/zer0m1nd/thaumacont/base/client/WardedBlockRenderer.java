package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.model.data.ModelData;
import me.zer0m1nd.thaumacont.base.content.WandFocusItem;
import me.zer0m1nd.thaumacont.base.content.WardedBlock;
import me.zer0m1nd.thaumacont.base.content.WardedBlockEntity;
import me.zer0m1nd.thaumacont.base.content.WardingFocusItem;

public class WardedBlockRenderer implements BlockEntityRenderer<WardedBlockEntity> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final UnwrappedView VIEW = new UnwrappedView();

    private static final class UnwrappedView implements BlockAndTintGetter {
        Level level;
        @Override public float getShade(Direction direction, boolean shade) { return level.getShade(direction, shade); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return level.getBlockTint(pos, resolver); }
        @Override public int getBrightness(LightLayer type, BlockPos pos) { return level.getBrightness(type, pos); }
        @Override public int getRawBrightness(BlockPos pos, int amount) { return level.getRawBrightness(pos, amount); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return level.getBlockEntity(pos); }
        @Override public BlockState getBlockState(BlockPos pos) { return WardedBlock.queryOriginal(level, pos); }
        @Override public FluidState getFluidState(BlockPos pos) { return level.getFluidState(pos); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
    }

    public WardedBlockRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(WardedBlockEntity ward, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = ward.getLevel();
        if (level == null) return;
        VIEW.level = level;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        var original = ward.original();
        var pos = ward.getBlockPos();
        double distSqr = player == null ? Double.MAX_VALUE : player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        long now = level.getGameTime();
        long ttl = distSqr <= 81.0 ? 2L : 20L;
        if (now < ward.clientMaskStamp || now - ward.clientMaskStamp >= ttl) {
            byte mask = 0;
            if (!original.isSolidRender(VIEW, pos)) {
                mask = 63;
            } else {
                for (int i = 0; i < DIRECTIONS.length; i++) {
                    var dir = DIRECTIONS[i];
                    if (Block.shouldRenderFace(original, VIEW, pos, dir, pos.relative(dir))) {
                        mask |= (byte) (1 << i);
                    }
                }
            }
            ward.clientVisibleMask = mask;
            ward.clientMaskStamp = now;
        }
        if (ward.clientVisibleMask == 0) return;

        var dispatcher = mc.getBlockRenderer();
        var model = dispatcher.getBlockModel(original);
        long seed = original.getSeed(pos);
        RANDOM.setSeed(seed);
        for (var type : model.getRenderTypes(original, RANDOM, ModelData.EMPTY)) {
            RANDOM.setSeed(seed);
            dispatcher.getModelRenderer().tesselateBlock(VIEW, model, original, pos, pose, buffers.getBuffer(type), true, RANDOM, seed, overlay, ModelData.EMPTY, type);
        }
        if (player == null || distSqr > 576.0 || !(WandFocusItem.attached(player.getMainHandItem()).getItem() instanceof WardingFocusItem)) return;
        boolean owner = ward.ownedBy(player);
        float ticks = player.tickCount;
        ConnectedFaces.render(pos, neighbour -> level.getBlockEntity(neighbour) instanceof WardedBlockEntity other && Objects.equals(other.owner(), ward.owner()),
                neighbour -> level.getBlockEntity(neighbour) instanceof WardedBlockEntity other && other.original().equals(original), pose, buffers,
                (float) Math.sin(ticks / 2 + pos.getX()) * .2f + .8f,
                (float) Math.sin(ticks / 3 + pos.getY()) * .2f + (owner ? .7f : .28f),
                (float) Math.sin(ticks / 4 + pos.getZ()) * .2f + .28f, owner ? .5f : .25f, false);
    }
}
