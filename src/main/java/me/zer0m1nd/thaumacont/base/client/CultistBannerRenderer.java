package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.content.CultistBannerBlock;
import me.zer0m1nd.thaumacont.base.content.CultistBannerBlockEntity;

public final class CultistBannerRenderer implements BlockEntityRenderer<CultistBannerBlockEntity> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("thaumacontinuum:textures/models/banner_cultist.png");
    private static final ResourceLocation BLANK=ResourceLocation.parse("thaumacontinuum:textures/models/banner_blank.png");
    private static final int[] COLORS={0xF0F0F0,15435844,12801229,6719955,14602026,4312372,14188952,0x434343,0xA0A0A0,2651799,8073150,2437522,5320730,3887386,11743532,0x1E1B1B};
    private final ModelPart pole,beam,tabLeft,tabRight,cloth;
    private static BlockEntityWithoutLevelRenderer itemRenderer;
    public CultistBannerRenderer(BlockEntityRendererProvider.Context context) { this(); }
    private CultistBannerRenderer() {
        var mesh=new MeshDefinition(); var root=mesh.getRoot();
        root.addOrReplaceChild("pole",CubeListBuilder.create().texOffs(62,0).addBox(0,0,-1,2,31,2),PartPose.offset(-1,-7,-2));
        root.addOrReplaceChild("beam",CubeListBuilder.create().texOffs(30,0).addBox(-7,-7,-1,14,2,2),PartPose.ZERO);
        root.addOrReplaceChild("left",CubeListBuilder.create().texOffs(0,29).addBox(-5,-7.5f,-1.5f,2,3,3),PartPose.ZERO);
        root.addOrReplaceChild("right",CubeListBuilder.create().texOffs(0,29).addBox(3,-7.5f,-1.5f,2,3,3),PartPose.ZERO);
        root.addOrReplaceChild("cloth",CubeListBuilder.create().texOffs(0,0).addBox(-7,0,-.5f,14,28,1),PartPose.offset(0,-5,0));
        var model=LayerDefinition.create(mesh,128,64).bakeRoot();
        pole=model.getChild("pole"); beam=model.getChild("beam"); tabLeft=model.getChild("left"); tabRight=model.getChild("right"); cloth=model.getChild("cloth");
    }
    @Override public void render(CultistBannerBlockEntity entity,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var state=entity.getBlockState(); var pos=entity.getBlockPos();
        float time=pos.getX()*7+pos.getY()*9+pos.getZ()*13+(entity.getLevel()==null ? 0 : entity.getLevel().getGameTime())+partial;
        draw(pose,buffers,light,overlay,state.getValue(CultistBannerBlock.ROTATION),state.getValue(CultistBannerBlock.WALL),time,true,entity.color(),entity.aspect());
    }
    private void draw(PoseStack pose,MultiBufferSource buffers,int light,int overlay,int rotation,boolean wall,float time,boolean world,int color,me.zer0m1nd.thaumacont.base.aspect.Aspect aspect) {
        pose.pushPose(); pose.translate(.5,1.5,.5); pose.mulPose(Axis.XP.rotationDegrees(180));
        if (world) pose.mulPose(Axis.YP.rotationDegrees(180+rotation*22.5f));
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(color<0 && aspect==null?TEXTURE:BLANK));
        if (!wall) pole.render(pose,out,light,overlay); else pose.translate(0,0,-.4125);
        beam.render(pose,out,light,overlay);
        int rgb=color>=0 && color<16?COLORS[color]:0xffffff;
        float red=(rgb>>16&255)/255f,green=(rgb>>8&255)/255f,blue=(rgb&255)/255f;
        tabLeft.render(pose,out,light,overlay,red,green,blue,1); tabRight.render(pose,out,light,overlay,red,green,blue,1);
        cloth.xRot=(.005f+.005f*net.minecraft.util.Mth.cos(time*(float)Math.PI*.02f))*(float)Math.PI;
        cloth.render(pose,out,light,overlay,red,green,blue,1);
        if (aspect!=null) {
            pose.pushPose(); pose.translate(0,0,.05001); pose.scale(.0375f,.0375f,.0375f);
            pose.mulPose(Axis.YP.rotationDegrees(180)); pose.mulPose(Axis.XP.rotation(-2*cloth.xRot)); pose.translate(0,12,0);
            var decal=buffers.getBuffer(TCRenderTypes.softParticle(ResourceLocation.parse("thaumacontinuum:"+aspect.texturePath())));
            int tint=aspect.color();
            // Tag coordinates increase downward in the original model space.
            ClientFocusEffects.quad(decal,pose.last().pose(),8,1,1,0,0,(tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f,.75f,light);
            pose.popPose();
        }
        pose.popPose();
    }
    public static BlockEntityWithoutLevelRenderer itemRenderer() {
        if (itemRenderer==null) {
            var mc=Minecraft.getInstance(); var renderer=new CultistBannerRenderer();
            itemRenderer=new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(),mc.getEntityModels()) {
                @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
                    pose.pushPose(); pose.translate(0,-.5,0);
                    renderer.draw(pose,buffers,light,overlay,0,false,0,false,CultistBannerBlockEntity.color(stack.getTag()),CultistBannerBlockEntity.aspect(stack.getTag())); pose.popPose();
                }
            };
        }
        return itemRenderer;
    }
}
