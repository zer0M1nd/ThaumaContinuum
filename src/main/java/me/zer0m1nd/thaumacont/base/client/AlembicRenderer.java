package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import me.zer0m1nd.thaumacont.base.content.AlembicBlockEntity;
import me.zer0m1nd.thaumacont.base.content.EssentiaTransport;
import me.zer0m1nd.thaumacont.base.content.TCArcane;

public class AlembicRenderer implements BlockEntityRenderer<AlembicBlockEntity> {
    private static final ResourceLocation MODEL=ResourceLocation.parse("thaumacontinuum:models/alembic.obj"),TEXTURE=ResourceLocation.parse("thaumacontinuum:textures/models/alembic.png"),BORE=ResourceLocation.parse("thaumacontinuum:textures/models/bore.png"),LABEL=ResourceLocation.parse("thaumacontinuum:textures/models/label.png");
    private static final RenderType ALEMBIC_RT=RenderType.entityCutoutNoCull(TEXTURE),BORE_RT=RenderType.entitySolid(BORE);
    private static final Direction[] DIRECTIONS=Direction.values();
    private static GroupedObjMesh mesh;
    private static BlockEntityWithoutLevelRenderer itemRenderer;
    private final net.minecraft.client.model.geom.ModelPart nozzle;
    public AlembicRenderer(BlockEntityRendererProvider.Context context) {
        var shape=new net.minecraft.client.model.geom.builders.MeshDefinition(); var root=shape.getRoot();
        root.addOrReplaceChild("tube",net.minecraft.client.model.geom.builders.CubeListBuilder.create().texOffs(106,42).addBox(2.5f,-2,-2,5,4,4),net.minecraft.client.model.geom.PartPose.offset(0,8,0));
        root.addOrReplaceChild("rim",net.minecraft.client.model.geom.builders.CubeListBuilder.create().texOffs(106,51).addBox(7,-2.5f,-2.5f,1,5,5),net.minecraft.client.model.geom.PartPose.offset(0,8,0));
        nozzle=net.minecraft.client.model.geom.builders.LayerDefinition.create(shape,128,64).bakeRoot();
    }
    public static void reload(net.minecraft.server.packs.resources.ResourceManager resources) { mesh=null; }
    private static int rotation(Direction side) { return switch(side) { case EAST->180; case SOUTH->90; case NORTH->270; default->0; }; }
    @Override public void render(AlembicBlockEntity alembic,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (mesh==null) try (var reader=new java.io.InputStreamReader(Minecraft.getInstance().getResourceManager().getResourceOrThrow(MODEL).open(),java.nio.charset.StandardCharsets.UTF_8)) { mesh=GroupedObjMesh.read(reader); }
        catch (java.io.IOException error) { throw new IllegalStateException("Cannot read alembic model",error); }
        var level=alembic.getLevel();
        if (level!=null) {
            long now=level.getGameTime();
            if (alembic.clientRenderStamp==Long.MIN_VALUE || now<alembic.clientRenderStamp || now-alembic.clientRenderStamp>=10L) {
                var below=level.getBlockState(alembic.getBlockPos().below());
                alembic.clientBelowKind=below.is(TCArcane.ALEMBIC.get()) ? (byte)2 : below.is(TCArcane.ALCHEMY_FURNACE.get()) ? (byte)1 : (byte)0;
                byte mask=0;
                for (int i=0;i<DIRECTIONS.length;i++) {
                    var side=DIRECTIONS[i];
                    if (!alembic.canOutput(side)) continue;
                    var pos=alembic.getBlockPos().relative(side);
                    if (!level.hasChunkAt(pos)) continue;
                    var neighborBe=level.getBlockEntity(pos);
                    if (neighborBe instanceof me.zer0m1nd.thaumacont.base.content.EssentiaTubeBlockEntity tube && tube.flow().kind()!=me.zer0m1nd.thaumacont.base.content.EssentiaTubeFlow.Kind.BUFFER) continue;
                    if (neighborBe instanceof EssentiaTransport other && other.connectable(side.getOpposite())) mask|=(byte)(1<<i);
                }
                alembic.clientNozzleMask=mask;
                alembic.clientRenderStamp=now;
            }
        }
        var out=TCRenderTypes.buffer(buffers,ALEMBIC_RT);
        pose.pushPose(); pose.translate(.5,0,.5); pose.pushPose(); pose.mulPose(Axis.XP.rotationDegrees(-90));
        if (level==null) { pose.translate(0,0,-.4); draw("Legs",pose,out,light,overlay); }
        else {
            pose.mulPose(Axis.ZP.rotationDegrees(rotation(alembic.facing())));
            if (alembic.clientBelowKind!=0) draw("TubeMain",pose,out,light,overlay);
            draw(alembic.clientBelowKind==2 ? "TubeSmall" : "Legs",pose,out,light,overlay);
        }
        draw("Pot",pose,out,light,overlay); draw("Panel",pose,out,light,overlay); pose.popPose();
        if (alembic.filter()!=null) {
            pose.pushPose(); pose.mulPose(Axis.YP.rotationDegrees(90+rotation(alembic.facing()))); pose.translate(0,.468,-.409);
            ClientFocusEffects.quad(TCRenderTypes.buffer(buffers,TCRenderTypes.softTranslucent(LABEL)),pose.last().pose(),.135f,1,0,0,1,1,1,1,1,light);
            pose.translate(0,0,-.001); pose.mulPose(Axis.ZP.rotationDegrees(180));
            ClientFocusEffects.quad(TCRenderTypes.buffer(buffers,TCRenderTypes.softTranslucent(alembic.filter().texture())),pose.last().pose(),.104f,1,1,0,0,.1f,.1f,.1f,.8f,light); pose.popPose();
        }
        pose.popPose();
        if (level!=null && alembic.clientNozzleMask!=0) {
            var boreOut=TCRenderTypes.buffer(buffers,BORE_RT);
            for (int i=0;i<DIRECTIONS.length;i++) {
                if ((alembic.clientNozzleMask & (1<<i))==0) continue;
                var side=DIRECTIONS[i];
                pose.pushPose(); pose.translate(.5,0,.5);
                if (side==Direction.UP) { pose.translate(.5,.5,0); pose.mulPose(Axis.ZP.rotationDegrees(90)); }
                else pose.mulPose(Axis.YP.rotationDegrees(switch(side) { case NORTH->90; case SOUTH->270; case WEST->180; default->0; }));
                nozzle.render(pose,boreOut,light,overlay); pose.popPose();
            }
        }
    }
    private static void draw(String group,PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer out,int light,int overlay) {
        mesh.drawGroup(group, pose, out, light, overlay, 1, 1, 1);
    }
    public static BlockEntityWithoutLevelRenderer itemRenderer() {
        if (itemRenderer==null) itemRenderer=new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels()) {
            final AlembicRenderer renderer=new AlembicRenderer(null);
            AlembicBlockEntity dummy;
            @Override public void renderByItem(net.minecraft.world.item.ItemStack stack,net.minecraft.world.item.ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
                if (dummy==null) dummy=new AlembicBlockEntity(net.minecraft.core.BlockPos.ZERO,TCArcane.ALEMBIC.get().defaultBlockState());
                pose.pushPose();pose.translate(0,.5,0);
                renderer.render(dummy,0,pose,buffers,light,overlay);
                pose.popPose();
            }
        };
        return itemRenderer;
    }
}
