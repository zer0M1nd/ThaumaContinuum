package me.zer0m1nd.thaumacont.base.content;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Modern material equivalence. The public class name remains for addon binary compatibility. */
@Mod.EventBusSubscriber(modid="thaumacontinuum")
public class LegacyCraftingCategories {
    public record Category(TagKey<Item> tag, List<ResourceLocation> members) {}
    private static final List<Category> CATEGORIES=create();
    private static volatile Map<Item,BitSet> ITEM_BITS=new ConcurrentHashMap<>();
    private static volatile int tagEpoch=1;
    private LegacyCraftingCategories() {}
    @SubscribeEvent public static void tagsUpdated(TagsUpdatedEvent event) {
        ITEM_BITS=new ConcurrentHashMap<>();
        tagEpoch++;
    }
    static int tagEpoch() { return tagEpoch; }
    static BitSet bitsFor(Item item) {
        return ITEM_BITS.computeIfAbsent(item, i -> {
            var probe=new ItemStack(i);
            var bits=new BitSet(CATEGORIES.size());
            for(int idx=0;idx<CATEGORIES.size();idx++) if(probe.is(CATEGORIES.get(idx).tag())) bits.set(idx);
            return bits;
        });
    }
    public static List<Category> categories() {return CATEGORIES;}
    public static boolean matches(ItemStack offered,ItemStack expected) {
        if(offered.isEmpty() || expected.isEmpty())return false;
        var a=bitsFor(offered.getItem());
        if(a.isEmpty())return false;
        return a.intersects(bitsFor(expected.getItem()));
    }
    private static List<Category> create() {
        var result=new ArrayList<Category>();
        for(String tag:List.of("minecraft:logs","minecraft:planks","minecraft:wooden_slabs","minecraft:wooden_stairs",
                "minecraft:saplings","minecraft:leaves","minecraft:music_discs","forge:rods/wooden","forge:dyes",
                "forge:glass","forge:glass_panes","forge:sand","forge:sandstone","forge:ingots/brick","forge:ingots/nether_brick",
                "forge:gems/diamond","forge:gems/emerald","forge:gems/quartz","forge:gems/lapis","forge:dusts/redstone",
                "forge:dusts/glowstone","forge:slimeballs","forge:storage_blocks/glowstone","forge:crops/wheat",
                "forge:crops/potato","forge:crops/carrot","forge:stone","forge:cobblestone"))add(result,tag);
        for(String material:List.of("gold","iron","lapis","diamond","redstone","emerald","quartz","coal","copper")) {
            add(result,"forge:ores/"+material);add(result,"forge:storage_blocks/"+material);
        }
        for(String material:List.of("iron","gold","copper")) {add(result,"forge:ingots/"+material);add(result,"forge:nuggets/"+material);}
        for(var type:ShardType.values())if(type!=ShardType.BALANCED)add(result,"forge:shards/"+type.material());
        for(var type:MaterialType.values())for(var tag:type.tags())add(result,tag);
        for(var type:NuggetType.values())type.tag().ifPresent(tag->add(result,tag));
        for(var type:ClusterType.values())add(result,type.tag());
        for(int ore=0;ore<8;ore++)add(result,LegacyOreBlock.tag(ore));
        return List.copyOf(result);
    }
    private static void add(List<Category> result,String tag) {
        var key=ItemTags.create(ResourceLocation.parse(tag));
        if(result.stream().noneMatch(c->c.tag().equals(key)))result.add(new Category(key,List.of()));
    }
}
