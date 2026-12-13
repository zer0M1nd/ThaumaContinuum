package me.zer0m1nd.thaumacont.base.content;

import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;
import me.zer0m1nd.thaumacont.base.api.research.ResearchCategories;

/** Optional TC4 and GregTech 5 alchemy. Recipes are resolved against the current server's item tags. */
@Mod.EventBusSubscriber(modid="thaumacontinuum")
public final class MetalAlchemy {
    public enum Metal {
        TIN("锡","vitreus"), SILVER("银","lucrum"), LEAD("铅","ordo"),
        ZINC("锌","sano"), ANTIMONY("锑","aqua"), NICKEL("镍","ignis"),
        COBALT("钴","instrumentum"), BISMUTH("铋","instrumentum"), STEEL("钢","ordo"),
        BRONZE("青铜","instrumentum"), ELECTRUM("琥珀金","lucrum"), BRASS("黄铜","instrumentum"),
        INVAR("殷钢","gelum"), CUPRONICKEL("白铜","permutatio","ignis"),
        BATTERY_ALLOY("电池合金","aqua","ordo"), SOLDERING_ALLOY("焊锡合金","aqua","vitreus"),
        ALUMINUM("铝","volatus","ordo","ignis");
        final String[] aspects;
        Metal(String translatedName,String... aspects){this.aspects=aspects;}
        public String material(){return name().toLowerCase(Locale.ROOT);}
        public String trans(){return "TRANS"+name().replace("_","");}
        public String pure(){return "PURE"+name().replace("_","");}
        String input(){return this==STEEL?"iron":material();}
        Map<String,Integer> costs(){
            var fees=new LinkedHashMap<String,Integer>();
            if(this!=STEEL)fees.put("metallum",2);
            for(String aspect:aspects)fees.put(aspect,1);
            return fees;
        }
        public boolean hasNugget(){return !materialItem("nuggets",material()).isEmpty();}
        public boolean hasCluster(){return !materialItem("ingots",material()).isEmpty() &&
                (!materialItem("ores",material()).isEmpty()||!materialItem("raw_materials",material()).isEmpty());}
    }
    private static final Map<Metal,RegistryObject<Item>> CLUSTERS=new EnumMap<>(Metal.class);
    private MetalAlchemy(){}
    static void register(DeferredRegister<Item> items) {
        for(var metal:Metal.values()) {
            CLUSTERS.put(metal,items.register(metal.material()+"_cluster",()->new Item(new Item.Properties())));
            ResearchCategories.registerEnablement(metal.trans(),metal::hasNugget);
            ResearchCategories.registerEnablement(metal.pure(),metal::hasCluster);
        }
        me.zer0m1nd.thaumacont.base.api.research.ResearchDataContributors.register("thaumacontinuum:optional_metal_icons",0,
                me.zer0m1nd.thaumacont.base.api.research.ResearchDataContributors.Phase.BEFORE_PUBLICATION,MetalAlchemy::materialize);
    }
    private static JsonObject materialize(JsonObject source) {
        var rows=new HashMap<String,Metal>();for(var metal:Metal.values())rows.put(metal.trans(),metal);
        var result=source.deepCopy();
        for(var category:result.getAsJsonArray("categories"))for(var value:category.getAsJsonObject().getAsJsonArray("research")) {
            var entry=value.getAsJsonObject();var metal=rows.get(entry.get("key").getAsString());if(metal==null)continue;
            var icon=entry.getAsJsonObject("icon_item");var nugget=materialItem("nuggets",metal.material());
            if(icon!=null&&icon.has("item")&&icon.get("item").getAsString().equals("thaumacontinuum:"+metal.material()+"_cluster")&&!nugget.isEmpty())
                icon.addProperty("item",ForgeRegistries.ITEMS.getKey(nugget.getItem()).toString());
            // Optional ancestors from the original metallurgy tree exist only if their materials do.
            if(entry.has("parents"))entry.getAsJsonArray("parents").asList().removeIf(parent->{
                var required=rows.get(parent.getAsString());return required!=null&&!required.hasNugget();
            });
        }
        return result;
    }
    public static Item cluster(Metal metal){return CLUSTERS.get(metal).get();}
    static List<String> names(String metal) {
        return metal.equals("aluminum")||metal.equals("aluminium") ? List.of("aluminum","aluminium") : List.of(metal);
    }
    private static Ingredient ingredient(String form,String material) {
        var ingredients=new com.google.gson.JsonArray();
        for(String m:names(material)){var tag=new JsonObject();tag.addProperty("tag","forge:"+form+"/"+m);ingredients.add(tag);}
        return Ingredient.fromJson(ingredients);
    }
    public static ItemStack materialItem(String form,String material) {
        return names(material).stream()
                .flatMap(n->ForgeRegistries.ITEMS.tags().getTag(ItemTags.create(ResourceLocation.parse("forge:"+form+"/"+n))).stream())
                .map(ForgeRegistries.ITEMS::getKey).filter(Objects::nonNull)
                .min(Comparator.comparingInt((ResourceLocation id)->switch(id.getNamespace()){
                    case "minecraft" -> 0; case "thaumacontinuum" -> 1; case "gtceu" -> 2; default -> 3;
                }).thenComparing(ResourceLocation::toString)).map(id->new ItemStack(ForgeRegistries.ITEMS.getValue(id))).orElse(ItemStack.EMPTY);
    }
    public static boolean ownsPurification(String material) {
        if(Set.of("iron","gold","copper").contains(material))return true;
        if(material.equals("aluminium"))material="aluminum";
        for(var m:Metal.values())if(m.material().equals(material))return m.hasCluster();
        return false;
    }
    public static boolean ownsTransmutation(String material) {
        if(Set.of("iron","gold","copper").contains(material))return true;
        if(material.equals("aluminium"))material="aluminum";
        for(var m:Metal.values())if(m.material().equals(material))return m.hasNugget();
        return false;
    }
    private static ResourceLocation id(String path){return ResourceLocation.parse("thaumacontinuum:"+path);}
    private static void crucible(Map<ResourceLocation,Recipe<?>> all,String path,String research,Ingredient catalyst,ItemStack output,Map<String,Integer> fees) {
        var key=id("crucible/"+path);if(all.containsKey(key))return;
        var definition=new JsonObject();definition.addProperty("research",research);definition.addProperty("legacy_order",32);
        definition.add("catalyst",catalyst.toJson());var result=new JsonObject();
        result.addProperty("item",ForgeRegistries.ITEMS.getKey(output.getItem()).toString());result.addProperty("count",output.getCount());
        definition.add("result",result);var aspects=new JsonObject();fees.forEach(aspects::addProperty);definition.add("aspects",aspects);
        all.put(key,new CrucibleRecipe(key,definition));
    }
    static void recipes(RecipeManager manager) {
        var all=new LinkedHashMap<ResourceLocation,Recipe<?>>();manager.getRecipes().forEach(r->all.put(r.getId(),r));
        int previous=all.size();
        for(var m:Metal.values()){
            String material=m.material();var nugget=materialItem("nuggets",material);
            if(!nugget.isEmpty())crucible(all,"transmute_"+material,m.trans(),ingredient("nuggets",m.input()),
                    nugget.copyWithCount(m==Metal.STEEL?1:3),m.costs());
            var ingot=materialItem("ingots",material);if(ingot.isEmpty())continue;
            var cluster=new ItemStack(cluster(m));
            for(String form:List.of("ores","raw_materials")) {
                if(materialItem(form,material).isEmpty())continue;
                int n=form.equals("ores")?2:1;
                crucible(all,"pure_"+material+(n==2?"":"_from_raw"),m.pure(),ingredient(form,material),cluster.copyWithCount(n),Map.of("metallum",n,"ordo",n));
            }
            // Keep clusters acquired in an earlier pack smeltable if the ingot still exists.
            var key=id(material+"_cluster_smelting");
            all.putIfAbsent(key,new SmeltingRecipe(key,"",CookingBookCategory.MISC,Ingredient.of(cluster),ingot.copyWithCount(2),2,200));
        }
        if(all.size()!=previous)manager.replaceRecipes(all.values());
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void starting(ServerAboutToStartEvent event){recipes(event.getServer().getRecipeManager());}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void reload(OnDatapackSyncEvent event){if(event.getPlayer()==null)recipes(event.getPlayerList().getServer().getRecipeManager());}
}
