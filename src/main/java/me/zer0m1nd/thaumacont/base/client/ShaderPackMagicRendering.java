package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Preserve TC's additive/alpha effects after world composition, including vanilla clouds. */
@Mod.EventBusSubscriber(modid="thaumacontinuum", value=Dist.CLIENT)
public final class ShaderPackMagicRendering {
    private static final List<Draw> pending = new ArrayList<>();
    private static final List<BufferBuilder> pool = new ArrayList<>();
    private static boolean drawing;
    private static boolean vanillaWorld;
    private record Draw(RenderType type, BufferBuilder builder, boolean sort,
                        Matrix4f modelView, Matrix4f projection, VertexSorting sorting,
                        float[] color) {}

    private ShaderPackMagicRendering() {}

    static VertexConsumer buffer(RenderType type, boolean sort) {
        // Iris replaces MultiBufferSource and bypasses RenderType.end. Own the buffer
        // from acquisition through upload so its batching cannot submit it early.
        if (ShaderPackShaders.shadowPass()) return DISCARD;
        var curMv = RenderSystem.getModelViewMatrix();
        var curProj = RenderSystem.getProjectionMatrix();
        var curSort = RenderSystem.getVertexSorting();
        var curCol = RenderSystem.getShaderColor();
        if (!pending.isEmpty()) {
            var last = pending.get(pending.size() - 1);
            if (last.type() == type && last.sort() == sort && last.sorting() == curSort
                    && last.modelView().equals(curMv) && last.projection().equals(curProj)
                    && Arrays.equals(last.color(), curCol)) {
                return last.builder();
            }
        }
        int index = pending.size();
        if (pool.size() <= index) pool.add(new BufferBuilder(type.bufferSize()));
        var builder = pool.get(index);
        builder.begin(type.mode(), type.format());
        pending.add(new Draw(type, builder, sort, new Matrix4f(curMv),
                new Matrix4f(curProj), curSort, curCol.clone()));
        return builder;
    }

    static boolean drawing() { return drawing; }
    static boolean shouldDefer() { return !drawing && (vanillaWorld || ShaderPackShaders.particlesInUse()); }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void worldStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            vanillaWorld = !ShaderPackShaders.particlesInUse();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && vanillaWorld) {
            // Block/entity geometry is present, but translucent terrain (including
            // jar glass) and distant clouds have not written depth yet.
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
            ShaderPackDepth.captureVanilla();
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        boolean vanilla = vanillaWorld;
        vanillaWorld = false;
        if (!pending.isEmpty()) drawPending(vanilla);
        EldritchMist.renderShaderPackFog(event.getProjectionMatrix());
    }

    private static void drawPending(boolean vanilla) {
        var modelView = RenderSystem.getModelViewStack();
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        var color = RenderSystem.getShaderColor().clone();
        boolean depthTest = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        boolean depthWrite = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        int depthFunction = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_DEPTH_FUNC);
        boolean boundTarget = false;
        boolean borrowedDepth = false;
        drawing = true;
        try {
            for (var draw : pending) {
                if (draw.sort()) draw.builder().setQuadSorting(draw.sorting());
                var rendered = draw.builder().end();
                if (rendered.isEmpty()) {
                    rendered.release();
                    continue;
                }
                if (!boundTarget) {
                    modelView.pushPose();
                    Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
                    borrowedDepth = vanilla ? ShaderPackDepth.bindVanilla() : ShaderPackDepth.bind();
                    boundTarget = true;
                }
                modelView.last().pose().set(draw.modelView());
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(draw.projection(), draw.sorting());
                var tint = draw.color();
                RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3]);
                draw.type().setupRenderState();
                // Never modify the pack's borrowed opaque depth. Translucent glass
                // must not hide the node it contains, while stone and hands still occlude.
                if (borrowedDepth) RenderSystem.depthMask(false);
                try {
                    BufferUploader.drawWithShader(rendered);
                } finally {
                    draw.type().clearRenderState();
                }
            }
        } finally {
            drawing = false;
            for (var draw : pending) if (draw.builder().building()) draw.builder().end().release();
            pending.clear();
            if (boundTarget) {
                // RenderType cleanup can disable depth testing or leave the borrowed depth read-only.
                // The hand pass and the next world frame must inherit the state from before the overlay.
                RenderSystem.depthMask(depthWrite);
                RenderSystem.depthFunc(depthFunction);
                if (depthTest) RenderSystem.enableDepthTest();
                else RenderSystem.disableDepthTest();
                modelView.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorting);
                RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
                Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            }
        }
    }

    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        for (var draw : pending) if (draw.builder().building()) draw.builder().end().release();
        pending.clear();
        pool.clear();
        vanillaWorld = false;
        ShaderPackDepth.close();
    }

    @SubscribeEvent
    public static void startFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        vanillaWorld = false;
        ShaderPackDepth.startFrame();
        // A world change/reload can abort a frame before AFTER_LEVEL.
        for (var draw : pending) if (draw.builder().building()) draw.builder().end().release();
        pending.clear();
    }

    private static final VertexConsumer DISCARD = new VertexConsumer() {
        @Override public VertexConsumer vertex(double x,double y,double z) { return this; }
        @Override public VertexConsumer color(int r,int g,int b,int a) { return this; }
        @Override public VertexConsumer uv(float u,float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u,int v) { return this; }
        @Override public VertexConsumer uv2(int u,int v) { return this; }
        @Override public VertexConsumer normal(float x,float y,float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r,int g,int b,int a) {}
        @Override public void unsetDefaultColor() {}
    };
}
