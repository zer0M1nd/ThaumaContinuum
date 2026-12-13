package me.zer0m1nd.thaumacont.base.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import me.zer0m1nd.thaumacont.base.content.FluxGooBlock;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BlockRenderDispatcher.class, remap = false)
public abstract class BlockRenderDispatcherMixin {
    // FiniteFluxModel already draws the surface. A zero-alpha liquid mesh still writes
    // depth and can cut holes in the model when the two surfaces sort differently.
    @Inject(method = {"renderLiquid", "m_234363_"}, at = @At("HEAD"), cancellable = true)
    private void thaumacontinuum$skipDuplicateGoo(BlockPos pos, BlockAndTintGetter level, VertexConsumer buffer,
                                                 BlockState block, FluidState fluid, CallbackInfo ci) {
        if (block.getBlock() instanceof FluxGooBlock) ci.cancel();
    }
}
