package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.research.ResearchCatalogs;
import me.zer0m1nd.thaumacont.base.research.ResearchDisplayItems;

/** Icons used by tutorial recommendations and the related-research panel. */
public final class ResearchLinkIcons {
    private ResearchLinkIcons() {}
    public static void draw(GuiGraphics g, String key, int x, int y, int size) { draw(g, key, x, y, size, 1f); }
    public static void draw(GuiGraphics g, String key, int x, int y, int size, float alpha) {
        var entry = ResearchCatalogs.bundled().find(key).orElse(null);
        if (entry == null) return;
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(size / 16f, size / 16f, 1);
            if (BookComponents.hidden(key)) {
                g.drawCenteredString(Minecraft.getInstance().font, "?", 8, 4, 0xffb5aa92);
            } else {
                var icon = entry.display().icon(System.currentTimeMillis());
                if (icon.isPresent() && icon.get().aspect().isPresent()) {
                    var aspect = TCAspects.catalog().require(icon.get().aspect().orElseThrow());
                    var view = me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(aspect);
                    int color = view.color();
                    g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
                    LegacyGui.blit(g, view.texture(), 0, 0, 0, 0, 16, 16, 16, 16);
                } else {
                    g.setColor(1, 1, 1, alpha);
                    if (icon.isPresent() && icon.get().item().isPresent()) {
                        ResearchDisplayItems.bundled().resolve(icon.get().item().orElseThrow(), System.currentTimeMillis())
                                .ifPresent(stack -> ResearchMirrorItems.draw(g, stack, 0, 0));
                    } else if (icon.isPresent() && icon.get().resource().isPresent()) {
                        LegacyGui.blit(g, ResourceLocation.parse(icon.get().resource().orElseThrow()), 0, 0, 0, 0, 16, 16, 16, 16);
                    }
                }
            }
        } finally {
            g.setColor(1, 1, 1, 1);
            g.pose().popPose();
        }
    }
}
