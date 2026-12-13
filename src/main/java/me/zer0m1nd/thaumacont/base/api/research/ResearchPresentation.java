package me.zer0m1nd.thaumacont.base.api.research;

import java.util.*;
import java.util.function.*;
import me.zer0m1nd.thaumacont.base.research.ResearchCatalog;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Display preferences never rewrite the authoritative research definition or its fingerprint. */
public final class ResearchPresentation {
    private record Order(String category,int rank) {}
    private record Background(String category,Supplier<Optional<String>> texture) {}
    private static final ExtensionRegistry<Order> ORDER=new ExtensionRegistry<>();
    private static final ExtensionRegistry<Background> BACKGROUNDS=new ExtensionRegistry<>();
    private static final ExtensionRegistry<BooleanSupplier> SEARCH=new ExtensionRegistry<>();
    private static final ExtensionRegistry<BiPredicate<String,me.zer0m1nd.thaumacont.base.research.ResearchBrowser.Node>> SEARCH_FILTERS=new ExtensionRegistry<>();
    public static void registerSearch(String id,int priority,BooleanSupplier enabled,BiPredicate<String,me.zer0m1nd.thaumacont.base.research.ResearchBrowser.Node> include){
        SEARCH.register(id,priority,enabled);SEARCH_FILTERS.register(id,priority,include);
    }
    public static boolean searchEnabled(boolean fallback){return fallback||SEARCH.entries().stream().anyMatch(entry->entry.value().getAsBoolean());}
    public static List<me.zer0m1nd.thaumacont.base.research.ResearchBrowser.Node> search(String category,List<me.zer0m1nd.thaumacont.base.research.ResearchBrowser.Node> candidates){
        return candidates.stream().filter(node->SEARCH_FILTERS.entries().stream().allMatch(entry->entry.value().test(category,node))).toList();
    }
    /** Pixel centres on the research grid. Bounds specify which centres the viewport may reach. */
    public record Point(int x, int y) {}
    public record Bounds(int minX, int minY, int maxXExclusive, int maxYExclusive) {}
    public record BackgroundLayer(net.minecraft.resources.ResourceLocation texture, int width, int height,
                                  int pixelScale, int anchorX, int anchorY, boolean repeatX, boolean repeatY, Bounds clip) {
        public BackgroundLayer {
            Objects.requireNonNull(texture);
            if (width <= 0 || height <= 0 || pixelScale <= 0) throw new IllegalArgumentException("Invalid layer size");
            Math.multiplyExact(width, pixelScale);
            Math.multiplyExact(height, pixelScale);
        }
    }
    private record Scoped<T>(String category, T provider) {}
    private static final ExtensionRegistry<Scoped<Supplier<List<BackgroundLayer>>>> LAYERS = new ExtensionRegistry<>();
    private static final ExtensionRegistry<Scoped<Function<Bounds, Bounds>>> BOUNDS = new ExtensionRegistry<>();
    private static final ExtensionRegistry<Scoped<BiFunction<String, Point, Optional<Point>>>> PLACEMENT = new ExtensionRegistry<>();

    public static void registerBackgroundLayers(String id, int priority, String category, Supplier<List<BackgroundLayer>> layers) {
        LAYERS.register(id, priority, new Scoped<>(category, layers));
    }
    public static void registerBounds(String id, int priority, String category, Function<Bounds, Bounds> bounds) {
        BOUNDS.register(id, priority, new Scoped<>(category, bounds));
    }
    public static void registerPlacement(String id, int priority, String category, BiFunction<String, Point, Optional<Point>> placement) {
        PLACEMENT.register(id, priority, new Scoped<>(category, placement));
    }
    public static List<BackgroundLayer> layers(String category) {
        for (var entry : LAYERS.entries()) if (entry.value().category().equals(category)) {
            var layers = entry.value().provider().get();
            if (!layers.isEmpty()) return layers;
        }
        return List.of();
    }
    public static Bounds bounds(String category, Bounds fallback) {
        for (var entry : BOUNDS.entries()) if (entry.value().category().equals(category))
            return entry.value().provider().apply(fallback);
        return fallback;
    }
    public static Point centre(String category, String key, Point fallback) {
        for (var entry : PLACEMENT.entries()) if (entry.value().category().equals(category)) {
            var point = entry.value().provider().apply(key, fallback);
            if (point.isPresent()) return point.get();
        }
        return fallback;
    }
    private ResearchPresentation() {}
    public static void registerCategoryOrder(String id,int priority,String category,int rank){ORDER.register(id,priority,new Order(category,rank));}
    public static void registerBackground(String id,int priority,String category,Supplier<Optional<String>> texture){BACKGROUNDS.register(id,priority,new Background(category,texture));}
    public static List<ResearchCatalog.Category> order(List<ResearchCatalog.Category> categories){
        return categories.stream().sorted(Comparator.<ResearchCatalog.Category>comparingInt(category ->
                category.key().equals("TUTORIAL") ? 0 : 1).thenComparingInt(category->{
            for(var entry:ORDER.entries())if(entry.value().category().equals(category.key()))return entry.value().rank();
            return 0;
        })).toList();
    }
    public static String background(String category,String fallback){
        for(var entry:BACKGROUNDS.entries())if(entry.value().category().equals(category)){
            var result=entry.value().texture().get();if(result.isPresent())return result.get();
        }
        return fallback;
    }
}
