package me.zer0m1nd.thaumacont.base.api.client.placement;

import com.mojang.blaze3d.vertex.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import me.zer0m1nd.thaumacont.base.client.ConnectedFaces;

public class PlacementPreview {
    public static void render(PoseStack pose, MultiBufferSource buffers, Vec3 camera, Collection<BlockPos> positions,
                              Function<BlockPos,BlockState> material, Predicate<BlockPos> ready) {
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        var blocks=new LinkedHashSet<>(positions);
        for(var pos:blocks) {
            if(!mc.level.hasChunkAt(pos))continue;
            boolean valid=ready.test(pos);var state=material.apply(pos);
            pose.pushPose();pose.translate(pos.getX()-camera.x,pos.getY()-camera.y,pos.getZ()-camera.z);
            if(state!=null && !state.isAir()) {
                var model=mc.getBlockRenderer().getBlockModel(state);
                var out=buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
                for(int side=0;side<=6;side++) {
                    Direction direction=side==6?null:Direction.values()[side];
                    if(direction!=null && blocks.contains(pos.relative(direction)))continue;
                    for(var quad:model.getQuads(state,direction,RandomSource.create(42),ModelData.EMPTY,null)) {
                        var vertices=quad.getVertices();int stride=vertices.length/4;
                        int tint=quad.isTinted()?mc.getBlockColors().getColor(state,mc.level,pos,quad.getTintIndex()):0xffffff;
                        var normal=quad.getDirection();
                        for(int v=0;v<4;v++) {
                            int i=v*stride;
                            out.vertex(pose.last().pose(),Float.intBitsToFloat(vertices[i]),Float.intBitsToFloat(vertices[i+1]),Float.intBitsToFloat(vertices[i+2]))
                                .color(valid?(tint>>16)&255:255,valid?(tint>>8)&255:56,valid?tint&255:56,88)
                                .uv(Float.intBitsToFloat(vertices[i+4]),Float.intBitsToFloat(vertices[i+5]))
                                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                                .normal(pose.last().normal(),normal.getStepX(),normal.getStepY(),normal.getStepZ()).endVertex();
                        }
                    }
                }
            }
            ConnectedFaces.render(pos,blocks::contains,blocks::contains,pose,buffers,valid?.30f:1,valid?.65f:.18f,valid?.95f:.18f,.35f,true);
            pose.popPose();
        }
    }
}
