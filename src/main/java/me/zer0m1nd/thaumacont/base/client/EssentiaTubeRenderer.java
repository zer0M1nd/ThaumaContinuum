package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import me.zer0m1nd.thaumacont.base.content.EssentiaTransport;
import me.zer0m1nd.thaumacont.base.content.EssentiaTubeBlockEntity;
import me.zer0m1nd.thaumacont.base.content.EssentiaTubeFlow.Kind;

/** Legacy tube dimensions and separate valve attachments; no world state is changed while rendering. */
public class EssentiaTubeRenderer implements BlockEntityRenderer<EssentiaTubeBlockEntity> {
    private static final ResourceLocation VALVE=ResourceLocation.parse("thaumacontinuum:textures/models/valve.png"),HANDLE=ResourceLocation.parse("thaumacontinuum:item/pipe_valve_handle");
    private static final RenderType CUTOUT_ATLAS=RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS),VALVE_RT=RenderType.entityCutoutNoCull(VALVE);
    private static final Direction[] DIRECTIONS=Direction.values();
    private static final Quaternionf[] ORIENT_QUATS=new Quaternionf[6];
    static {
        for (var d:DIRECTIONS) ORIENT_QUATS[d.get3DDataValue()]=new Quaternionf().rotationAxis((float)Math.PI/2,d.getStepX(),d.getStepY(),d.getStepZ());
    }
    private static final Map<Block,ItemStack> HANDLE_STACKS=new IdentityHashMap<>();
    private record Box(String texture,float x,float y,float z,float X,float Y,float Z) {}
    private static final Map<Box,List<BakedQuad>> CUBES=new HashMap<>();
    private static final FaceBakery BAKERY=new FaceBakery();
    private static BlockEntityWithoutLevelRenderer itemRenderer;
    private final String keyPrefix=getClass().getName()+":";
    private final net.minecraft.client.model.geom.ModelPart rod;
    public EssentiaTubeRenderer(BlockEntityRendererProvider.Context context) {
        var mesh=new net.minecraft.client.model.geom.builders.MeshDefinition();
        mesh.getRoot().addOrReplaceChild("rod",net.minecraft.client.model.geom.builders.CubeListBuilder.create().texOffs(0,10).addBox(-1,2,-1,2,2,2),net.minecraft.client.model.geom.PartPose.ZERO);
        rod=net.minecraft.client.model.geom.builders.LayerDefinition.create(mesh,64,32).bakeRoot();
    }
    public static void reload(net.minecraft.server.packs.resources.ResourceManager resources) { CUBES.clear(); }
    @Override public void render(EssentiaTubeBlockEntity tube,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        EssentiaVentParticles.maintain(tube);
        var kind=tube.flow().kind(); var level=tube.getLevel(); boolean item=level==null;
        int metal=0xffffff;
        String texture=kind==Kind.BUFFER ? "pipe_buffer" : kind==Kind.RESTRICTED ? "pipe_restrict" : "pipe_1";
        byte connMask; byte extMask; byte neighborMask; boolean external;
        if (item) {
            connMask=(byte)((1<<Direction.DOWN.get3DDataValue())|(1<<Direction.UP.get3DDataValue()));
            extMask=0; neighborMask=0; external=false;
        } else {
            long now=level.getGameTime();
            if (tube.clientConnStamp==Long.MIN_VALUE || now<tube.clientConnStamp || now-tube.clientConnStamp>=10L) {
                byte cm=0,em=0,nm=0; boolean ext=false;
                for (int i=0;i<DIRECTIONS.length;i++) {
                    var side=DIRECTIONS[i]; int bit=1<<side.get3DDataValue();
                    var adj=tube.adjacent(side);
                    var opposite=side.getOpposite();
                    boolean hasNeighbor=adj!=null
                            && me.zer0m1nd.thaumacont.base.api.transport.EssentiaConnections.connects(adj,opposite,adj instanceof EssentiaTransport)
                            && adj instanceof EssentiaTransport other && other.connectable(opposite);
                    if (hasNeighbor) nm|=(byte)bit;
                    boolean bellows=kind==Kind.BUFFER && adj instanceof me.zer0m1nd.thaumacont.base.content.BellowsBlockEntity b && b.facing()==opposite;
                    boolean conn=tube.connectable(side) && (hasNeighbor || bellows);
                    if (conn) {
                        cm|=(byte)bit;
                        if (!(adj instanceof EssentiaTubeBlockEntity)) em|=(byte)bit;
                        if (!(adj instanceof me.zer0m1nd.thaumacont.base.content.EssentiaJarBlockEntity)
                                && (!(adj instanceof EssentiaTubeBlockEntity otherTube) || otherTube.flow().kind()==Kind.BUFFER)) ext=true;
                    }
                }
                tube.clientConnMask=cm; tube.clientExtMask=em; tube.clientNeighborMask=nm; tube.clientExternal=ext;
                tube.clientConnStamp=now;
            }
            connMask=tube.clientConnMask; extMask=tube.clientExtMask; neighborMask=tube.clientNeighborMask; external=tube.clientExternal;
        }
        int axes=0;
        boolean c4=(connMask&16)!=0, c5=(connMask&32)!=0;
        if (c4 || c5) { cube(pose,buffers,light,overlay,texture,c4?((extMask&16)!=0?-6:0):7,7,7,c5?16+((extMask&32)!=0?6:0):9,9,9,metal); axes++; }
        boolean c0=(connMask&1)!=0, c1=(connMask&2)!=0;
        if (c0 || c1) { cube(pose,buffers,light,overlay,texture,7,c0?((extMask&1)!=0?-6:0):7,7,9,c1?16+((extMask&2)!=0?6:0):9,9,metal); axes++; }
        boolean c2=(connMask&4)!=0, c3=(connMask&8)!=0;
        if (c2 || c3) { cube(pose,buffers,light,overlay,texture,7,7,c2?((extMask&4)!=0?-6:0):7,9,9,c3?16+((extMask&8)!=0?6:0):9,metal); axes++; }
        if (kind==Kind.FILTER) {
            cube(pose,buffers,light,overlay,"pipe_filter",5.5f,5.5f,5.5f,10.5f,10.5f,10.5f,metal);
            cube(pose,buffers,light,overlay,"pipe_filter_core",5.5f,5.5f,5.5f,10.5f,10.5f,10.5f,tube.flow().filter()==null ? metal : tube.flow().filter().color());
        } else if (kind==Kind.BUFFER) cube(pose,buffers,light,overlay,texture,4,4,4,12,12,12,metal);
        else if (kind==Kind.VALVE || !item && (axes==0 || external)) cube(pose,buffers,light,overlay,"pipe_2",6,6,6,10,10,10,metal);
        else cube(pose,buffers,light,overlay,kind==Kind.RESTRICTED ? texture : "pipe_3",6.5f,6.5f,6.5f,9.5f,9.5f,9.5f,metal);
        if (item && kind==Kind.ONEWAY) cube(pose,buffers,light,overlay,"pipe_oneway",6.984f,1.6f,6.984f,9.016f,14.4f,9.016f,0xffffff);
        if (kind==Kind.VALVE) {
            pose.pushPose(); orient(pose,item ? Direction.EAST : tube.flow().facing());
            pose.mulPose(Axis.YP.rotationDegrees(-tube.rotation()*1.5f)); pose.translate(0,-tube.rotation()/360*.12f,0);
            rod.render(pose,buffers.getBuffer(VALVE_RT),light,overlay);
            pose.mulPose(Axis.XP.rotationDegrees(90)); pose.translate(0,0,-.275); pose.scale(.5f,.5f,.4f);
            var mc=Minecraft.getInstance(); var model=mc.getModelManager().getModel(HANDLE);
            var block=tube.getBlockState().getBlock();
            var handleStack=HANDLE_STACKS.computeIfAbsent(block,ItemStack::new);
            mc.getItemRenderer().render(handleStack,net.minecraft.world.item.ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
            pose.popPose();
        }
        renderAttachments(tube,partial,pose,buffers,light,overlay);
        if (!item && kind==Kind.ONEWAY && (neighborMask&(1<<tube.flow().facing().getOpposite().get3DDataValue()))!=0) {
            pose.pushPose(); orient(pose,tube.flow().facing()); pose.scale(1.1f,.5f,1.1f); pose.translate(0,-.5,0);
            var valveBuf=buffers.getBuffer(VALVE_RT);
            for (int index=0;index<3;index++) { rod.render(pose,valveBuf,light,overlay,.45f,.5f,1,1); pose.translate(0,-.25,0); } pose.popPose();
        }
        if (!item && kind==Kind.BUFFER) for (int i=0;i<DIRECTIONS.length;i++) {
            var side=DIRECTIONS[i];
            if (tube.flow().choke(side)>0 && tube.flow().open(side) && (neighborMask&(1<<side.get3DDataValue()))!=0) {
                pose.pushPose(); orient(pose,side.getOpposite()); pose.scale(1.2f,1,1.2f); pose.translate(0,-.5,0); boolean closed=tube.flow().choke(side)==2;
                rod.render(pose,buffers.getBuffer(VALVE_RT),light,overlay,closed?1:.3f,.3f,closed?.3f:1,1); pose.popPose();
            }
        }
    }
    protected ResourceLocation textureId(String texture) { return ResourceLocation.parse("thaumacontinuum:block/"+texture); }
    protected float[] textureUv(String texture) { return null; }
    protected void renderAttachments(EssentiaTubeBlockEntity tube,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {}
    private static void orient(PoseStack pose,Direction direction) {
        pose.translate(.5,.5,.5);
        if (direction.getAxis().isHorizontal()) pose.mulPose(Axis.YP.rotationDegrees(90));
        else { pose.mulPose(Axis.XP.rotationDegrees(-90)); pose.mulPose(Axis.XP.rotationDegrees(90*direction.getStepY())); }
        pose.mulPose(ORIENT_QUATS[direction.get3DDataValue()]);
    }
    protected void cube(PoseStack pose,MultiBufferSource buffers,int light,int overlay,String texture,float x,float y,float z,float X,float Y,float Z,int color) {
        if(x<0){cube(pose,buffers,light,overlay,texture,0,y,z,X,Y,Z,color);pose.pushPose();pose.translate(-1,0,0);cube(pose,buffers,light,overlay,texture,x+16,y,z,16,Y,Z,color);pose.popPose();return;}
        if(y<0){cube(pose,buffers,light,overlay,texture,x,0,z,X,Y,Z,color);pose.pushPose();pose.translate(0,-1,0);cube(pose,buffers,light,overlay,texture,x,y+16,z,X,16,Z,color);pose.popPose();return;}
        if(z<0){cube(pose,buffers,light,overlay,texture,x,y,0,X,Y,Z,color);pose.pushPose();pose.translate(0,0,-1);cube(pose,buffers,light,overlay,texture,x,y,z+16,X,Y,16,color);pose.popPose();return;}
        if(X>16){cube(pose,buffers,light,overlay,texture,x,y,z,16,Y,Z,color);pose.pushPose();pose.translate(1,0,0);cube(pose,buffers,light,overlay,texture,0,y,z,X-16,Y,Z,color);pose.popPose();return;}
        if(Y>16){cube(pose,buffers,light,overlay,texture,x,y,z,X,16,Z,color);pose.pushPose();pose.translate(0,1,0);cube(pose,buffers,light,overlay,texture,x,0,z,X,Y-16,Z,color);pose.popPose();return;}
        if(Z>16){cube(pose,buffers,light,overlay,texture,x,y,z,X,Y,16,color);pose.pushPose();pose.translate(0,0,1);cube(pose,buffers,light,overlay,texture,x,y,0,X,Y,Z-16,color);pose.popPose();return;}
        var key=new Box(keyPrefix+texture,x,y,z,X,Y,Z);
        var quads=CUBES.computeIfAbsent(key,box->{
            var id=textureId(texture);
            var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
            var faces=new EnumMap<Direction,BlockElementFace>(Direction.class); for (var side:DIRECTIONS) faces.put(side,new BlockElementFace(null,-1,"#tube",new BlockFaceUV(textureUv(texture),0)));
            var from=new Vector3f(x,y,z); var to=new Vector3f(X,Y,Z); new BlockElement(from,to,faces,null,true);
            var result=new ArrayList<BakedQuad>(6); faces.forEach((side,face)->result.add(BAKERY.bakeQuad(from,to,face,sprite,side,net.minecraft.client.resources.model.BlockModelRotation.X0_Y0,null,true,id))); return result;
        });
        var out=buffers.getBuffer(CUTOUT_ATLAS);
        var last=pose.last();
        float r=(color>>16&255)/255f, g=(color>>8&255)/255f, b=(color&255)/255f;
        for (int i=0,len=quads.size();i<len;i++) out.putBulkData(last,quads.get(i),r,g,b,light,overlay);
    }
    public static BlockEntityWithoutLevelRenderer itemRenderer() {
        if (itemRenderer==null) itemRenderer=new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels()) {
            final EssentiaTubeRenderer renderer=new EssentiaTubeRenderer(null);
            final Map<Block,EssentiaTubeBlockEntity> dummies=new IdentityHashMap<>();
            @Override public void renderByItem(ItemStack stack,net.minecraft.world.item.ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
                if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssentiaTubeItem item) {
                    var block=item.getBlock();
                    var dummy=dummies.computeIfAbsent(block,blk->(EssentiaTubeBlockEntity)((me.zer0m1nd.thaumacont.base.content.EssentiaTubeBlock)blk).newBlockEntity(net.minecraft.core.BlockPos.ZERO,blk.defaultBlockState()));
                    renderer.render(dummy,0,pose,buffers,light,overlay);
                }
            }
        }; return itemRenderer;
    }
}
