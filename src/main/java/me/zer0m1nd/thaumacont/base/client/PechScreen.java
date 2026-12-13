package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import me.zer0m1nd.thaumacont.base.content.PechMenu;

public  class PechScreen extends AbstractContainerScreen<PechMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("thaumacontinuum:textures/gui/gui_pech.png");
    public PechScreen(PechMenu menu,Inventory inventory,Component title) { super(menu,inventory,title); }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) { LegacyGui.blit(g,TEXTURE,leftPos,topPos,0,0,imageWidth,imageHeight); if (menu.ready()) LegacyGui.blit(g,TEXTURE,leftPos+67,topPos+24,176,0,25,25); }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}
    @Override public void render(GuiGraphics g,int x,int y,float partial) { renderBackground(g); super.render(g,x,y,partial); renderTooltip(g,x,y); }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (x>=leftPos+67 && x<leftPos+92 && y>=topPos+24 && y<topPos+49 && menu.ready()) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);
            minecraft.player.playSound(me.zer0m1nd.thaumacont.base.content.TCSounds.PECH_DICE.get(),.5f,.95f+minecraft.level.random.nextFloat()*.1f); return true;
        }
        return super.mouseClicked(x,y,button);
    }
}
