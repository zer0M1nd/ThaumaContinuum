package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import me.zer0m1nd.thaumacont.base.content.PortableHoleBlockEntity;
import me.zer0m1nd.thaumacont.base.content.TCArcane;

/** The original sixteen projected layers share two render states: a base and an additive field. */
public class PortableHoleRenderer implements BlockEntityRenderer<PortableHoleBlockEntity> {
    private static final ResourceLocation TUNNEL = texture("tunnel"), FIELD = texture("particlefield"), DISTANT = texture("particlefield32");
    private static final Direction[] FACES = Direction.values();
    private static final Face[] GEOMETRY = new Face[FACES.length];
    private static final Layer[] LAYERS = new Layer[16];
    private static final Layer FAR_LAYER = new Layer(0, 1, 1, 0, .5f, .5f, .5f);

    private record Face(Vec3 normal, Vec3 right, Vec3 up, Vec3[] corners) {}
    private record Layer(float depth, float scale, double cos, double sin, float red, float green, float blue) {}

    static {
        for (var direction : FACES) {
            var normal = Vec3.atLowerCornerOf(direction.getNormal());
            var up = direction.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
            var right = up.cross(normal);
            var center = new Vec3(.5, .5, .5).add(normal.scale(.499));
            var corners = new Vec3[4];
            for (int i = 0; i < 4; i++) {
                double x = i < 2 ? -.5 : .5, y = i == 0 || i == 3 ? -.5 : .5;
                corners[i] = center.add(right.scale(x)).add(up.scale(y));
            }
            GEOMETRY[direction.ordinal()] = new Face(normal, right, up, corners);
        }
        var random = new Random(31100);
        for (int i = 0; i < LAYERS.length; i++) {
            float tint = i == 0 ? .1f : 1 / (17f - i);
            float r = random.nextFloat() * .5f + .1f, g = random.nextFloat() * .5f + .4f, b = random.nextFloat() * .5f + .5f;
            if (i == 0) r = g = b = 1;
            double angle = Math.toRadians((i * i * 4321 + i * 9) * 2);
            LAYERS[i] = new Layer(i == 0 ? 65 : 16 - i, i == 0 ? .125f : i == 1 ? .5f : .0625f,
                    Math.cos(angle), Math.sin(angle), r * tint, g * tint, b * tint);
        }
    }

    public PortableHoleRenderer(BlockEntityRendererProvider.Context context) {}
    private static ResourceLocation texture(String name) { return ResourceLocation.parse("thaumacontinuum:textures/misc/" + name + ".png"); }

    @Override public void render(PortableHoleBlockEntity hole, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = hole.getLevel();
        if (level == null) return;
        var pos = hole.getBlockPos();
        int faces = 0;
        for (var direction : FACES) {
            var neighbour = pos.relative(direction);
            var state = level.getBlockState(neighbour);
            if (!state.is(TCArcane.PORTABLE_HOLE.get()) && state.isSolidRender(level, neighbour))
                faces |= 1 << direction.ordinal();
        }
        if (faces == 0) return;
        var origin = Vec3.atLowerCornerOf(pos);
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean near = camera.distanceToSqr(origin.x + .5, origin.y + .5, origin.z + .5) < 512;
        var matrix = pose.last().pose();
        double scroll = (System.currentTimeMillis() % 700000L) / 250000.0;
        var base = TCRenderTypes.buffer(buffers, TCRenderTypes.orb(near ? TUNNEL : DISTANT));
        drawFaces(base, matrix, origin, camera, faces, near, 0, 1, scroll);
        if (near) {
            var field = TCRenderTypes.buffer(buffers, TCRenderTypes.runes(FIELD));
            drawFaces(field, matrix, origin, camera, faces, true, 1, LAYERS.length, scroll);
        }
    }

    private static void drawFaces(VertexConsumer out, Matrix4f matrix, Vec3 origin, Vec3 camera,
            int mask, boolean near, int first, int end, double scroll) {
        for (var direction : FACES) {
            if ((mask & (1 << direction.ordinal())) == 0) continue;
            var face = GEOMETRY[direction.ordinal()];
            // All four corners lie in one plane, so the projection ratio is constant across a quad.
            double distance = Math.abs(origin.dot(face.normal) + face.corners[0].dot(face.normal) - camera.dot(face.normal));
            double cameraU = camera.dot(face.right), cameraV = camera.dot(face.up);
            double offsetU = origin.dot(face.right) - cameraU, offsetV = origin.dot(face.up) - cameraV;
            for (int i = first; i < end; i++) {
                var layer = near ? LAYERS[i] : FAR_LAYER;
                double ratio = distance < 1e-5 ? 1 : 1 + layer.depth / distance;
                for (int c = 0; c < 4; c++) {
                    var point = face.corners[c];
                    double u = c < 2 ? 0 : 1, v = c == 0 || c == 3 ? 0 : 1;
                    if (near) {
                        double a = cameraU + (offsetU + point.dot(face.right)) * ratio - .5;
                        double b = cameraV + (offsetV + point.dot(face.up)) * ratio - .5;
                        u = (a * layer.cos - b * layer.sin + .5) * layer.scale;
                        v = (a * layer.sin + b * layer.cos + .5) * layer.scale + scroll;
                    }
                    out.vertex(matrix, (float)point.x, (float)point.y, (float)point.z)
                            .color(layer.red, layer.green, layer.blue, 1).uv((float)u, (float)v).uv2(180).endVertex();
                }
            }
        }
    }
}
