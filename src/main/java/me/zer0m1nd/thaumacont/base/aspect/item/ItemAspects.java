package me.zer0m1nd.thaumacont.base.aspect.item;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspects;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="thaumacontinuum")
public  class ItemAspects {
    private static volatile ItemAspectResolver direct;
    private static java.util.List<ItemAspectRule> authoredRules=java.util.List.of();
    private static Map<ResourceLocation,JsonElement> authoredFiles=Map.of();
    public static synchronized void inference(java.util.List<ItemAspectRule> additional){
        var rules=new ArrayList<>(authoredRules);rules.addAll(additional);
        direct=new me.zer0m1nd.thaumacont.base.aspect.editor.EditorItemResolver(new ItemAspectResolver(rules,TCAspects.catalog(),false,me.zer0m1nd.thaumacont.base.aspect.recipe.InferenceLimits.server(),AspectRegistryTargets.itemTags()),
            me.zer0m1nd.thaumacont.base.aspect.editor.EditorResources.server(),TCAspects.catalog(),
            (id,tag)->ForgeRegistries.ITEMS.getValue(new ResourceLocation(id)).builtInRegistryHolder().is(ItemTags.create(new ResourceLocation(tag))));
        cached=null;
        var files=new java.util.TreeMap<ResourceLocation,JsonElement>(authoredFiles);
        files.put(ResourceLocation.parse("thaumacontinuum:advanced_inference"),ItemAspectJson.encode(additional));
        me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("item_aspects",files);
    }
    private record SessionCache(LegacyItemIdentity identity,me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData recipes,
            me.zer0m1nd.thaumacont.base.aspect.AspectCatalog catalog,ItemAspectResolver direct,PotionAspectData potions,me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData crafting,ItemBaseAspectSession session) {}
    private static volatile SessionCache cached;
    @net.minecraftforge.eventbus.api.SubscribeEvent public static synchronized void tagsUpdated(net.minecraftforge.event.TagsUpdatedEvent event) {
        cached=null;
        if(direct!=null)direct.clearTagCache();
        ItemStackAspects.tagsUpdated();
    }
    private ItemAspects() {}

    public static void addReloadListener(AddReloadListenerEvent event) { event.addListener(new Reload()); }
    public static synchronized void stopped(ServerStoppedEvent event) { direct = null;cached=null;me.zer0m1nd.thaumacont.base.aspect.editor.EditorResources.clear(); }

    public static ItemAspectResolver directResolver() {
        var current = direct;
        if (current == null) throw new IllegalStateException("Item aspect data has not loaded");
        return current;
    }

    public static Optional<AspectAmounts> direct(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return Optional.empty();
        return directResolver().resolve(id.toString(), tag -> stack.is(ItemTags.create(new ResourceLocation(tag))),stack.getTag());
    }

    /** Reuse base calculations until definitions or tags change; stack/NBT bonuses remain per-stack. */
    public static ItemBaseAspectSession baseSession() {
        var identity=LegacyItemMappings.identity();var recipes=RecipeAspects.data();var catalog=TCAspects.catalog();var resolver=directResolver();var potions=PotionAspects.data();
        var crafting=me.zer0m1nd.thaumacont.base.aspect.recipe.RuntimeCraftingAspects.data();
        var snap=cached;
        if(snap!=null&&snap.identity()==identity&&snap.recipes()==recipes&&snap.catalog()==catalog&&snap.direct()==resolver&&snap.potions()==potions&&snap.crafting()==crafting)return snap.session();
        synchronized (ItemAspects.class) {
            snap=cached;
            if(snap!=null&&snap.identity()==identity&&snap.recipes()==recipes&&snap.catalog()==catalog&&snap.direct()==resolver&&snap.potions()==potions&&snap.crafting()==crafting)return snap.session();
            var session=new ItemBaseAspectSession(identity, recipes, catalog, resolver,
                    (id, tag) -> ForgeRegistries.ITEMS.getValue(new ResourceLocation(id)).builtInRegistryHolder()
                            .is(ItemTags.create(new ResourceLocation(tag))), PotionAspects::decorate,crafting);
            cached=new SessionCache(identity,recipes,catalog,resolver,potions,crafting,session);return session;
        }
    }

    private static  class Reload extends SimpleJsonResourceReloadListener {
        Reload() { super(new Gson(), "item_aspects"); }
        @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            var rules = new ArrayList<ItemAspectRule>();
            files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> rules.addAll(ItemAspectJson.decodeKnown(entry.getValue(), TCAspects.catalog(), AspectRegistryTargets::item)));
            direct = new me.zer0m1nd.thaumacont.base.aspect.editor.EditorItemResolver(new ItemAspectResolver(rules,TCAspects.catalog(),false,me.zer0m1nd.thaumacont.base.aspect.recipe.InferenceLimits.server(),AspectRegistryTargets.itemTags()),
                    me.zer0m1nd.thaumacont.base.aspect.editor.EditorResources.load(manager),TCAspects.catalog(),
                    (id,tag)->ForgeRegistries.ITEMS.getValue(new ResourceLocation(id)).builtInRegistryHolder().is(ItemTags.create(new ResourceLocation(tag))));
            authoredRules=java.util.List.copyOf(rules);authoredFiles=Map.copyOf(files);
            me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("item_aspects",files);
            ThaumaContinuum.LOGGER.info("Loaded {} direct item aspect rules for {} items", direct.ruleCount(), direct.itemCount());
        }
    }
}
