package me.zer0m1nd.thaumacont.base.client;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.network.*;
import me.zer0m1nd.thaumacont.base.research.InventoryAspectDisplay;

@Mod.EventBusSubscriber(modid="thaumacontinuum",value=Dist.CLIENT)
public  class InventoryAspectOverlay {
    public static final int INTRINSIC_COLOR = 0xffffffff;
    public static final int EXTRA_COLOR = 0xff55ff55;
    private static final int OUTLINE_COLOR = 0xff000000;
    public static java.util.function.Function<Screen,ItemStack> viewerHover = ignored -> ItemStack.EMPTY;
    private static Screen screen;
    private static ItemStack hovered=ItemStack.EMPTY;
    private static List<InventoryAspectDisplay.Icon> icons=List.of();
    private static boolean self;
    private static int request;
    private static long nextQuery;
    private static int dataVersion=-1;
    private static Connection connection;
    private static ResourceLocation texture(String name) { return name.startsWith("_")?ResourceLocation.parse("thaumacontinuum:textures/aspects/"+name+".png"):me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.texture(name); }
    private static void clear() { screen=null;self=false;hovered=ItemStack.EMPTY;icons=List.of();nextQuery=0;request++;connection=null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    @SubscribeEvent public static void opened(ScreenEvent.Opening event) { clear(); }
    public static void receive(InventoryAspectsReply packet,Connection source) {
        if(source!=connection || packet.request()!=request || Minecraft.getInstance().screen!=screen)return;
        icons=packet.icons();
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST) public static void render(ScreenEvent.Render.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || mc.getConnection()==null || mc.mouseHandler.isMouseGrabbed())return;
        if(!InventoryScanHover.holdingScanner()&&!InventoryAspectDisplay.visible(TCConfig.CLIENT.displayAspects.get(),Screen.hasShiftDown()))return;
        var current=event.getScreen();
        var container=current instanceof AbstractContainerScreen<?> menu ? menu : null;
        var stack=viewerHover.apply(current);
        if(stack.isEmpty() && container!=null && container.getSlotUnderMouse()!=null)stack=container.getSlotUnderMouse().getItem();
        if(current instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen creative && stack.isEmpty()) {
            for(var candidate:creative.getMenu().slots) {
                int x=creative.getGuiLeft()+candidate.x, y=creative.getGuiTop()+candidate.y;
                if(candidate.isActive() && event.getMouseX()>=x && event.getMouseX()<x+16 && event.getMouseY()>=y && event.getMouseY()<y+16) {
                    stack=candidate.getItem();break;
                }
            }
        }
        boolean onSelf=container!=null&&stack.isEmpty()&&container.getMenu().getCarried().is(me.zer0m1nd.thaumacont.base.content.TCItems.THAUMOMETER.get())&&InventoryScanHover.hoveringSelf(container,event.getMouseX(),event.getMouseY());
        if(stack.isEmpty()&&!onSelf){if(!hovered.isEmpty()||self)clear();return;}
        if(screen!=current || self!=onSelf || !ItemStack.isSameItemSameTags(hovered,stack)) {
            self=onSelf;
            screen=current;hovered=stack.copyWithCount(1);icons=List.of();request++;nextQuery=0;
        }
        long now=mc.level.getGameTime();
        if(dataVersion!=ClientItemAspects.version()){dataVersion=ClientItemAspects.version();icons=List.of();nextQuery=0;}
        if(now>=nextQuery) {
            connection=mc.getConnection().getConnection();nextQuery=now+10;
            if(onSelf)TCNetwork.CHANNEL.sendToServer(new InventoryAspectsRequest(request,ItemStack.EMPTY));
            else icons=ClientItemAspects.resolve(hovered).map(value->InventoryAspectDisplay.present(value.identity(),value.intrinsic(),value.extra(),ClientKnowledge.displaySnapshot().orElse(null))).orElse(List.of());
        }
        var g=event.getGuiGraphics();g.pose().pushPose();g.pose().translate(0,0,500);com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        try {
            for(int i=0;i<icons.size();i++) {
                var icon=icons.get(i);int x=event.getMouseX()+9+i*18,y=event.getMouseY()-34;
                g.setColor(1,1,1,1);LegacyGui.blit(g,texture("_back"),x-2,y-2,0,0,20,20,20,20);
                var aspect=me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().find(icon.tag()).orElse(null);
                if(aspect==null)LegacyGui.blit(g,texture(icon.tag().equals(me.zer0m1nd.thaumacont.base.research.ScanIdentity.EMPTY_ICON)?"_empty":"_unknown"),x,y,0,0,16,16,16,16);
                else {
                    int color=aspect.color();g.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,1);
                    LegacyGui.blit(g,texture(aspect.tag()),x,y,0,0,16,16,16,16);g.setColor(1,1,1,1);
                    drawAmount(g,mc.font,icon,x,y);
                }
            }
        } finally { g.setColor(1,1,1,1);g.pose().popPose();com.mojang.blaze3d.systems.RenderSystem.disableBlend(); }
    }
    /** Render intrinsic (white), extra-only (green), or intrinsic+extra (white x + green +y). */
    public static void drawAmount(GuiGraphics g,Font font,InventoryAspectDisplay.Icon icon,int x,int y) {
        int intrinsic=icon.amount(),extra=icon.extra();
        if(intrinsic<=0&&extra<=0)return;
        String basePart=intrinsic>0?Integer.toString(intrinsic):"";
        String extraPart=extra>0?(intrinsic>0?"+"+extra:Integer.toString(extra)):"";
        int baseWidth=font.width(basePart),extraWidth=font.width(extraPart),totalWidth=baseWidth+extraWidth;
        float scale=totalWidth>34?0.5f*34f/totalWidth:0.5f;
        g.pose().pushPose();
        g.pose().translate(x+16,y+16,0);
        g.pose().scale(scale,scale,1);
        int tx=-totalWidth,ty=-font.lineHeight;
        String full=basePart+extraPart;
        for(int[] delta:new int[][]{{-1,0},{1,0},{0,-1},{0,1}})g.drawString(font,full,tx+delta[0],ty+delta[1],OUTLINE_COLOR,false);
        if(!basePart.isEmpty())g.drawString(font,basePart,tx,ty,INTRINSIC_COLOR,false);
        if(!extraPart.isEmpty())g.drawString(font,extraPart,tx+baseWidth,ty,EXTRA_COLOR,false);
        g.pose().popPose();
    }
    private InventoryAspectOverlay() {}
}
