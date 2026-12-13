package me.zer0m1nd.thaumacont.base.api.client;

import java.util.*;
import java.util.function.*;
import net.minecraft.resources.ResourceLocation;
import me.zer0m1nd.thaumacont.base.research.ResearchDefinition;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Client setup providers for item icons, overlays and narrowly keyed book text substitutions. */
public final class ResearchPresentationClient {
    public record IconContext(String research,long milliseconds,boolean locked) {}
    public record Icon(ResearchDefinition.Stack stack,List<ResourceLocation> overlays) {public Icon {overlays=List.copyOf(overlays);}}
    @FunctionalInterface public interface IconProvider {Icon select(IconContext context,Icon current);}
    @FunctionalInterface public interface TextToken {String patch(String locale,String current);}
    private record Text(String key,TextToken token) {}
    private static final ExtensionRegistry<IconProvider> ICONS=new ExtensionRegistry<>();
    private static final ExtensionRegistry<Text> TEXT=new ExtensionRegistry<>();
    public record NodeContext(me.zer0m1nd.thaumacont.base.research.ResearchBrowser.Node node, int centerX, int centerY) {}
    @FunctionalInterface public interface Pan { void panTo(double centerX, double centerY, int easeTicks); }
    public record OverlayContext(int left, int top, int width, int height, double centerX, double centerY,
                                 me.zer0m1nd.thaumacont.base.research.ResearchBrowser.View view, Pan pan) {
        public void panTo(double x, double y, int easeTicks) { pan.panTo(x, y, easeTicks); }
    }
    public interface CategoryOverlay {
        void draw(net.minecraft.client.gui.GuiGraphics graphics, OverlayContext context, int mouseX, int mouseY);
        default boolean hit(OverlayContext context, double x, double y) { return false; }
        default boolean click(OverlayContext context, double x, double y, int button) { return false; }
    }
    private record Scoped<T>(String category, T provider) {}
    private static final ExtensionRegistry<Scoped<BiConsumer<net.minecraft.client.gui.GuiGraphics, NodeContext>>> UNDERLAYS = new ExtensionRegistry<>();
    private static final ExtensionRegistry<Scoped<CategoryOverlay>> OVERLAYS = new ExtensionRegistry<>();

    public static void registerNodeUnderlay(String id, int priority, String category, BiConsumer<net.minecraft.client.gui.GuiGraphics, NodeContext> draw) {
        UNDERLAYS.register(id, priority, new Scoped<>(category, draw));
    }
    public static void drawUnderlay(net.minecraft.client.gui.GuiGraphics graphics, String category, NodeContext node) {
        for (var entry : UNDERLAYS.entries()) if (entry.value().category().equals(category))
            entry.value().provider().accept(graphics, node);
    }
    public static void registerCategoryOverlay(String id, int priority, String category, CategoryOverlay overlay) {
        OVERLAYS.register(id, priority, new Scoped<>(category, overlay));
    }
    public static List<CategoryOverlay> overlays(String category) {
        return OVERLAYS.entries().stream().map(ExtensionRegistry.Entry::value)
                .filter(entry -> entry.category().equals(category)).map(Scoped::provider).toList();
    }
    private ResearchPresentationClient() {}
    public static void registerIcon(String id,int priority,IconProvider provider){ICONS.register(id,priority,provider);}
    public static void registerTextToken(String id,int priority,String key,TextToken token){TEXT.register(id,priority,new Text(key,token));}
    public static Icon icon(IconContext context,ResearchDefinition.Stack fallback){
        var result=new Icon(fallback,List.of());for(var entry:ICONS.entries())result=Objects.requireNonNull(entry.value().select(context,result));return result;
    }
    public static String text(String locale,String key,String value){
        for(var entry:TEXT.entries())if(entry.value().key().equals(key))value=Objects.requireNonNull(entry.value().token().patch(locale,value));return value;
    }
}
