package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import me.zer0m1nd.thaumacont.base.api.research.ResearchPresentation;
import me.zer0m1nd.thaumacont.base.api.client.ResearchPresentationClient;
import me.zer0m1nd.thaumacont.base.client.background.ResearchBackgroundTextures;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import me.zer0m1nd.thaumacont.base.research.ResearchBrowser;
import me.zer0m1nd.thaumacont.base.research.ResearchBrowserLines;
import me.zer0m1nd.thaumacont.base.research.ResearchCatalog;
import me.zer0m1nd.thaumacont.base.research.ResearchDefinition;
import me.zer0m1nd.thaumacont.base.research.ResearchBrowserLayout;

/** Original book atlas and animated tree drawing. The screen supplies resolved, real item icons. */
public  class ResearchBrowserArtwork {
    private static final ResourceLocation GUI = texture("gui/gui_research");
    private static final ResourceLocation NODES = texture("misc/nodes"), PARTICLES = texture("misc/particles");
    @FunctionalInterface public interface ItemIcon {
        void draw(GuiGraphics graphics, ResearchDefinition.Stack stack, int x, int y, boolean locked);
    }
    private ResearchBrowserArtwork() {}
    private static ResourceLocation texture(String path) { return ResourceLocation.parse("thaumacontinuum:textures/" + path + ".png"); }

    public static void draw(GuiGraphics g, ResearchBrowser.View view, List<ResearchCatalog.Category> categories,
                            int left, int top, double panX, double panY, float ticks, long milliseconds,
                            Set<String> highlighted, ItemIcon itemIcon) {
        draw(g,view,categories,left,top,panX,panY,ticks,milliseconds,highlighted,itemIcon,ResearchBrowserLayout.NORMAL,1.0);
    }
    public static void draw(GuiGraphics g,ResearchBrowser.View view,List<ResearchCatalog.Category> categories,
                            int left,int top,double panX,double panY,float ticks,long milliseconds,
                            Set<String> highlighted,ItemIcon itemIcon,ResearchBrowserLayout layout) {
        draw(g,view,categories,left,top,panX,panY,ticks,milliseconds,highlighted,itemIcon,layout,1.0);
    }
    public static void draw(GuiGraphics g,ResearchBrowser.View view,List<ResearchCatalog.Category> categories,
                            int left,int top,double panX,double panY,float ticks,long milliseconds,
                            Set<String> highlighted,ItemIcon itemIcon,ResearchBrowserLayout layout,double zoom) {
        draw(g,view,categories,left,top,panX,panY,ticks,milliseconds,highlighted,itemIcon,layout,zoom,false);
    }
    public static void draw(GuiGraphics g,ResearchBrowser.View view,List<ResearchCatalog.Category> categories,
                            int left,int top,double panX,double panY,float ticks,long milliseconds,
                            Set<String> highlighted,ItemIcon itemIcon,ResearchBrowserLayout layout,double zoom,boolean maximum) {
        java.util.Objects.requireNonNull(itemIcon);
        double scale = Double.isFinite(zoom) && zoom > 0 ? zoom : 1.0;
        var bounds = view.bounds();
        double scrollX = bounds.clampX(panX), scrollY = bounds.clampY(panY);
        if (scale == 1.0) { scrollX = Math.floor(scrollX); scrollY = Math.floor(scrollY); }
        int x = left + 16, y = top + 17;
        int vw = layout.viewportWidth(), vh = layout.viewportHeight();
        double centerX = scrollX + vw / 2.0, centerY = scrollY + vh / 2.0;
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        g.setColor(1, 1, 1, 1);
        g.enableScissor(x, y, x + vw, y + vh);
        try {
            var layers = ResearchPresentation.layers(view.category().key());
            boolean expanded = layers.isEmpty() && (maximum || scale < 1.0);
            if (!expanded) ResearchBackgroundTextures.idle();
            if (layers.isEmpty()) {
                double u = backgroundOffset(scrollX, bounds.minX(), bounds.maxXExclusive(), 288);
                double v = backgroundOffset(scrollY, bounds.minY(), bounds.maxYExclusive(), 316);
                double bgCenterX = u / 2.0 + vw / 4.0, bgCenterY = v / 2.0 + vh / 4.0;
                double bgStartX = bgCenterX - vw / (4.0 * scale), bgStartY = bgCenterY - vh / (4.0 * scale);
                int tileStartX = (int) Math.floor(bgStartX), tileStartY = (int) Math.floor(bgStartY);
                double fracX = bgStartX - tileStartX, fracY = bgStartY - tileStartY;
                int bw = (int) Math.ceil(vw / (2.0 * scale) + fracX) + 1;
                int bh = (int) Math.ceil(vh / (2.0 * scale) + fracY) + 1;
                g.pose().pushPose();
                try {
                    g.pose().translate(x, y, 0);
                    g.pose().scale((float) (2.0 * scale), (float) (2.0 * scale), 1f);
                    g.pose().translate(-fracX, -fracY, 0);
                    var background = ResourceLocation.parse(me.zer0m1nd.thaumacont.base.api.research.ResearchPresentation.background(view.category().key(), view.category().background()));
                    var quilt = expanded ? ResearchBackgroundTextures.lookup(background) : null;
                    int tile = quilt == null ? 256 : 512;
                    if (quilt != null) {
                        background = quilt;
                        tileStartX += 128;
                        tileStartY += 128;
                    }
                    // Scale the background synchronously with the tree around the viewport center;
                    // mirrored repetition joins even non-tileable addon backgrounds without seams.
                    for (var horizontal : MirroredBackground.spans(tileStartX, bw, tile))
                        for (var vertical : MirroredBackground.spans(tileStartY, bh, tile))
                            LegacyGui.blit(g, background,
                                    horizontal.offset(), vertical.offset(), horizontal.length(), vertical.length(),
                                    horizontal.textureStart(), vertical.textureStart(), horizontal.textureLength(), vertical.textureLength(), tile, tile);
                } finally { g.pose().popPose(); }
            }
            g.pose().pushPose();
            try {
                g.pose().translate(x + vw / 2.0, y + vh / 2.0, 0);
                g.pose().scale((float) scale, (float) scale, 1f);
                g.pose().translate(-centerX, -centerY, 0);
                for (var layer : layers)
                    drawLayer(g, layer, centerX, centerY, vw / (2.0 * scale), vh / (2.0 * scale));
                for (var link : view.links()) {
                    var source = view.nodes().stream().filter(node -> node.research().key().equals(link.source())).findFirst();
                    var target = view.nodes().stream().filter(node -> node.research().key().equals(link.target())).findFirst();
                    if (source.map(node -> node.research().tutorial()).orElse(false)
                            && target.map(node -> node.research().mirror()).orElse(false))
                        dashed(g, link.x(), link.y(), link.targetX(), link.targetY(), 0xff8b8374);
                    else line(g, ResearchBrowserLines.sample(link, ticks));
                }
                RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
                double halfW = vw / (2.0 * scale), halfH = vh / (2.0 * scale);
                double minVisX = centerX - halfW - 40, maxVisX = centerX + halfW + 40;
                double minVisY = centerY - halfH - 40, maxVisY = centerY + halfH + 40;
                for (var node : view.nodes()) {
                    if (node.x() < minVisX || node.y() < minVisY || node.x() > maxVisX || node.y() > maxVisY) continue;
                    ResearchPresentationClient.drawUnderlay(g, view.category().key(),
                            new ResearchPresentationClient.NodeContext(node, node.x() + 11, node.y() + 11));
                    drawNode(g, node, node.x(), node.y(), ticks, milliseconds, highlighted, itemIcon);
                }
                g.flush();
            } finally { g.pose().popPose(); }
        } finally { g.setColor(1, 1, 1, 1); g.disableScissor(); }
        tabs(g, categories, view.category().key(), left, top, milliseconds, highlighted,layout);
        if(layout.equals(ResearchBrowserLayout.NORMAL))LegacyGui.blit(g,GUI,left,top,0,0,256,230);
        else {
            int[] sx={0,16,240},sy={0,17,213},sw={16,224,16},sh={17,196,17};
            int[] dx={0,16,layout.width()-16},dy={0,17,layout.height()-17};
            int[] dw={16,layout.viewportWidth(),16},dh={17,layout.viewportHeight(),17};
            for(int row=0;row<3;row++)for(int col=0;col<3;col++)
                LegacyGui.blit(g,GUI,left+dx[col],top+dy[row],dw[col],dh[row],sx[col],sy[row],sw[col],sh[row],256,256);
        }
        RenderSystem.disableBlend();
    }
    private static void drawLayer(GuiGraphics g, ResearchPresentation.BackgroundLayer layer,
                                  double centerX, double centerY, double halfW, double halfH) {
        int x0 = (int) Math.floor(centerX - halfW), y0 = (int) Math.floor(centerY - halfH);
        int x1 = (int) Math.ceil(centerX + halfW), y1 = (int) Math.ceil(centerY + halfH);
        var clip = layer.clip();
        if (clip != null) {
            x0 = Math.max(x0, clip.minX()); y0 = Math.max(y0, clip.minY());
            x1 = Math.min(x1, clip.maxXExclusive()); y1 = Math.min(y1, clip.maxYExclusive());
        }
        int w = layer.width() * layer.pixelScale(), h = layer.height() * layer.pixelScale();
        int startX = layer.anchorX(), startY = layer.anchorY();
        if (layer.repeatX()) startX = x0 - Math.floorMod(x0 - startX, w);
        else x1 = Math.min(x1, startX + w);
        if (layer.repeatY()) startY = y0 - Math.floorMod(y0 - startY, h);
        else y1 = Math.min(y1, startY + h);
        for (int y = startY; y < y1; y += h) for (int x = startX; x < x1; x += w) {
            int left = Math.max(x, x0), top = Math.max(y, y0);
            int width = Math.min(x + w, x1) - left, height = Math.min(y + h, y1) - top;
            if (width > 0 && height > 0)
                LegacyGui.blit(g, layer.texture(), left, top, left - x, top - y, width, height, w, h);
        }
    }
    private static double backgroundOffset(double value, int minimum, int maximum, int extent) {
        int range = Math.abs(maximum - minimum);
        return range == 0 ? 0 : (value - minimum) / range * extent;
    }
    private static void drawNode(GuiGraphics g, ResearchBrowser.Node node, int x, int y, float ticks, long milliseconds,
                                 Set<String> highlighted, ItemIcon itemIcon) {
        var entry = node.original();
        float opacity=node.research().mirror()?.5f:1;
        if (entry.warp() > 0) {
            g.setColor(68 / 255f, 0, 85 / 255f, .66f);
            int frame = 31 - Math.floorMod((int) ticks, 32);
            LegacyGui.blit(g,NODES, x + 11 - 40, y + 11 - 40, 80, 80, frame, 5, 1, 1, 32, 32);
        }
        float brightness = switch (node.state()) {
            case COMPLETE -> 1;
            case LOCKED -> .3f;
            case AVAILABLE -> (float) Math.sin(Math.floorMod(milliseconds, 600) / 600.0 * Math.PI * 2) * .25f + .75f;
        };
        g.setColor(brightness, brightness, brightness, opacity);
        LegacyGui.blit(g,GUI, x - 2, y - 2, node.frame().u(), 230, 26, 26);
        if (entry.has(ResearchDefinition.Flag.SPECIAL)) LegacyGui.blit(g,GUI, x - 2, y - 2, 26, 230, 26, 26);
        if (highlighted.contains(entry.key())) sparkle(g, x - 5, y - 5, milliseconds);
        boolean locked = node.iconLocked();
        // Legacy highlights leave unlocked icons fully bright; locked resource icons still use their dark tint below.
        float iconTint = highlighted.contains(entry.key()) ? 1 : !locked ? brightness : .1f;
        g.setColor(iconTint, iconTint, iconTint, opacity);
        var icon=entry.display().icon(milliseconds);
        if (icon.isPresent() && icon.get().aspect().isPresent()) {
            var aspect = me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().require(icon.get().aspect().orElseThrow());
            var view = me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(aspect);
            int color = view.color();
            float tint = locked ? .2f : iconTint;
            g.setColor((color >> 16 & 255) / 255f * tint, (color >> 8 & 255) / 255f * tint, (color & 255) / 255f * tint, opacity);
            full(g, view.texture(), x + 3, y + 3);
        } else if (icon.isPresent() && icon.get().item().isPresent()) {
            var display=me.zer0m1nd.thaumacont.base.api.client.ResearchPresentationClient.icon(new me.zer0m1nd.thaumacont.base.api.client.ResearchPresentationClient.IconContext(node.research().key(),milliseconds,locked),icon.get().item().orElseThrow());
            itemIcon.draw(g,display.stack(),x+3,y+3,locked);
            for(var overlay:display.overlays()){
                RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
                LegacyGui.blit(g,overlay,x+3,y+3,0,0,16,16,16,16);
            }
        }
        else icon.flatMap(ResearchDefinition.Icon::resource).ifPresent(resource -> {
            if (locked) g.setColor(.2f, .2f, .2f, opacity);
            full(g, ResourceLocation.parse(resource), x + 3, y + 3);
        });
        g.setColor(1, 1, 1, 1);
    }
    private static void tabs(GuiGraphics g, List<ResearchCatalog.Category> categories, String selected, int x, int y,
                             long milliseconds, Set<String> highlighted,ResearchBrowserLayout layout) {
        for (int index = 0; index < categories.size(); index++) {
            var category = categories.get(index); boolean right = index >= layout.rows(), active = category.key().equals(selected);
            int tabX = x + layout.tabX(index), tabY = y + layout.tabY(index);
            g.setColor(1, 1, 1, 1);
            tab(g, tabX, tabY, active ? 152 : 176, right);
            int iconX = x - 19 + (right ? layout.width()+8 + (active ? 14 : 6) : active ? 0 : 8);
            if (highlighted.contains(category.key())) sparkle(g, iconX - 8, tabY - 4, milliseconds);
            var iconId=ResourceLocation.parse(category.icon());
            if (net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(iconId))
                g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(iconId)),iconX,tabY+4);
            else full(g,iconId,iconX,tabY+4);
            if (!active) tab(g, tabX, tabY, 200, right);
        }
    }
    private static void tab(GuiGraphics g, int x, int y, int u, boolean reversed) {
        // Reverse UVs without reversing face winding under modern culling.
        LegacyGui.blit(g,GUI, x, y, 24, 24, u + (reversed ? 24 : 0), 232, reversed ? -24 : 24, 24, 256, 256);
    }
    private static void full(GuiGraphics g, ResourceLocation texture, int x, int y) { LegacyGui.blit(g,texture, x, y, 0, 0, 16, 16, 16, 16); }
    private static void sparkle(GuiGraphics g, int x, int y, long milliseconds) {
        g.setColor(1, 1, 1, 1);
        LegacyGui.blit(g,PARTICLES, x, y, (int) Math.floorMod(milliseconds / 50, 16) * 16, 80, 16, 16);
    }
    private static void line(GuiGraphics g, List<ResearchBrowserLines.Point> points) {
        if (points.size() < 2) return;
        g.flush(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 1; i < points.size(); i++) {
            var a = points.get(i - 1); var b = points.get(i);
            float dx = b.x() - a.x(), dy = b.y() - a.y(), length = (float) Math.hypot(dx, dy);
            if (length == 0) continue;
            float normalX = -dy / length * .5f, normalY = dx / length * .5f;
            for (int corner = 0; corner < 4; corner++) {
                var point = corner == 0 || corner == 3 ? a : b; float side = corner < 2 ? 1 : -1;
                buffer.vertex(g.pose().last().pose(), point.x() + normalX * side, point.y() + normalY * side, 0)
                        .color(point.red(), point.green(), point.blue(), point.alpha()).endVertex();
            }
        }
        BufferUploader.drawWithShader(buffer.end()); RenderSystem.disableBlend();
    }
    public static void dashed(GuiGraphics g,int x,int y,int targetX,int targetY,int color) {
        double distance=Math.hypot(targetX-x,targetY-y);
        if(distance==0)return;
        for(int step=0;step<=distance;step+=5) {
            int px=x+(int)Math.round((targetX-x)*step/distance),py=y+(int)Math.round((targetY-y)*step/distance);
            g.fill(px,py,px+2,py+2,color);
        }
    }
}
