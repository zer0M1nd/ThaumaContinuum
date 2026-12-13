package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import me.zer0m1nd.thaumacont.base.content.StorageChestLayout;
import me.zer0m1nd.thaumacont.base.content.StorageChestMenu;

public class StorageChestScreen extends AbstractContainerScreen<StorageChestMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("minecraft:textures/gui/container/generic_54.png");
    private StorageChestLayout layout;
    private int first;
    private boolean dragging;
    public StorageChestScreen(StorageChestMenu menu,Inventory inventory,Component title){super(menu,inventory,title);}

    @Override protected void init(){
        layout=StorageChestLayout.fit(menu.getRowCount()*9,width,height);
        imageWidth=layout.width(); imageHeight=layout.height();
        inventoryLabelX=layout.playerX(); inventoryLabelY=imageHeight-94;
        super.init(); scrollTo(first);
    }
    private void scrollTo(int row){first=layout.clamp(row);menu.arrange(layout,first);}
    private int trackX(){return leftPos+imageWidth-13;}
    private int trackY(){return topPos+17;}
    private int trackHeight(){return 18*layout.rows();}
    private int thumb(){return Math.max(8,trackHeight()*layout.rows()/(layout.rows()+layout.lastRow()));}
    private void drag(double y){int range=trackHeight()-thumb();if(range>0)scrollTo((int)Math.round((y-trackY()-thumb()/2.0)*layout.lastRow()/range));}
    @Override public boolean mouseScrolled(double x,double y,double amount){
        if(layout.lastRow()>0 && x>=leftPos && x<leftPos+imageWidth && y>=trackY() && y<trackY()+trackHeight()){
            scrollTo(first-(int)Math.signum(amount));return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0 && layout.lastRow()>0 && x>=trackX()-1 && x<trackX()+9 && y>=trackY() && y<trackY()+trackHeight()){
            dragging=true;drag(y);return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(dragging){drag(y);return true;}return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(dragging){dragging=false;return true;}return super.mouseReleased(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        g.fill(leftPos+1,topPos+1,leftPos+imageWidth-1,topPos+imageHeight-1,0xffc6c6c6);
        g.hLine(leftPos+2,leftPos+imageWidth-3,topPos,0xff171717);
        g.hLine(leftPos+2,leftPos+imageWidth-3,topPos+imageHeight-1,0xff171717);
        g.vLine(leftPos,topPos+1,topPos+imageHeight-2,0xff171717);
        g.vLine(leftPos+imageWidth-1,topPos+1,topPos+imageHeight-2,0xff171717);
        g.hLine(leftPos+2,leftPos+imageWidth-3,topPos+1,0xffffffff);
        g.vLine(leftPos+1,topPos+1,topPos+imageHeight-2,0xffffffff);
        g.hLine(leftPos+2,leftPos+imageWidth-3,topPos+imageHeight-2,0xff555555);
        g.vLine(leftPos+imageWidth-2,topPos+1,topPos+imageHeight-2,0xff555555);
        for(var slot:menu.slots) if(slot.isActive()) g.blit(TEXTURE,leftPos+slot.x-1,topPos+slot.y-1,7,17,18,18);
        if(layout.lastRow()>0){
            int top=trackY()+(trackHeight()-thumb())*first/layout.lastRow();
            g.fill(trackX(),trackY(),trackX()+7,trackY()+trackHeight(),0xff666666);
            g.fill(trackX()+1,top,trackX()+6,top+thumb(),0xffdddddd);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);}
}
