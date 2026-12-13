package me.zer0m1nd.thaumacont.base.data;

import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectJson;

public  class ItemAspectProvider implements DataProvider {
    private final PackOutput output;
    public ItemAspectProvider(PackOutput output) { this.output = output; }
    @Override public CompletableFuture<?> run(CachedOutput cache) {
        // Complete authored definitions now live in item_aspects/explicit.json.
        var woods = DataProvider.saveStable(cache, ItemAspectJson.encode(MagicalWoodAspects.build()),
                output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("thaumacontinuum/item_aspects/magical_woods.json"));
        var vanilla = DataProvider.saveStable(cache, ItemAspectJson.encode(java.util.List.of()),
                output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("thaumacontinuum/item_aspects/vanilla_direct.json"));
        return CompletableFuture.allOf(woods, vanilla);
    }
    @Override public String getName() { return "Thauma Continuum direct vanilla item aspect mappings"; }
}
