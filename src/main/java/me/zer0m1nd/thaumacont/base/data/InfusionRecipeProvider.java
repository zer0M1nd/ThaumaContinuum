package me.zer0m1nd.thaumacont.base.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;

/** Original wand-related infusion definitions. Values are data transcribed from ConfigRecipes. */
public  class InfusionRecipeProvider implements DataProvider {
    private final PackOutput output;
    public InfusionRecipeProvider(PackOutput output) { this.output=output; }
    @Override public CompletableFuture<?> run(CachedOutput cache) {
        var recipes=new LinkedHashMap<String,JsonObject>();
        recipes.put("sanity_checker",recipe("SANITYCHECK",4,"thaumacontinuum:thaumometer","thaumacontinuum:sanity_checker",costs("cognitio",24,"sensus",24,"alienis",8),"thaumacontinuum:mirrored_glass","thaumacontinuum:zombie_brain","minecraft:diamond"));
        recipes.put("sinister_stone",recipe("SINSTONE",5,"minecraft:flint","thaumacontinuum:sinister_stone",costs("sensus",8,"tenebrae",8,"alienis",8,"auram",8),"thaumacontinuum:nitor","thaumacontinuum:order_shard","thaumacontinuum:knowledge_fragment","thaumacontinuum:entropy_shard"));
        recipes.put("brain_jar",recipe("JARBRAIN",4,"thaumacontinuum:essentia_jar","thaumacontinuum:brain_jar",costs("cognitio",10,"sensus",10,"exanimis",20),"thaumacontinuum:zombie_brain","minecraft:spider_eye","minecraft:water_bucket","minecraft:spider_eye"));
        recipes.put("item_mirror",recipe("MIRROR",1,"thaumacontinuum:mirrored_glass","thaumacontinuum:item_mirror",costs("iter",8,"tenebrae",8,"permutatio",8),"minecraft:gold_ingot","minecraft:gold_ingot","minecraft:gold_ingot","minecraft:ender_pearl"));
        recipes.put("hand_mirror",recipe("MIRRORHAND",5,"thaumacontinuum:item_mirror","thaumacontinuum:hand_mirror",costs("instrumentum",16,"iter",16),"minecraft:stick","minecraft:compass","minecraft:map"));
        recipes.put("primal_crusher",recipe("PRIMALCRUSHER",6,"thaumacontinuum:primordial_pearl","thaumacontinuum:primal_crusher",costs("perfodio",24,"instrumentum",24,"perditio",16,"vacuos",16,"telum",16,"alienis",16,"lucrum",16),"thaumacontinuum:primal_charm","thaumacontinuum:void_pickaxe","thaumacontinuum:void_shovel","thaumacontinuum:primal_charm","thaumacontinuum:elemental_pickaxe","thaumacontinuum:elemental_shovel"));
        for (int index:new int[]{1,2,4,5}) recipes.get("primal_crusher").getAsJsonArray("components").get(index).getAsJsonObject().addProperty("damage",-1);
        recipes.put("traveling_trunk",recipe("TRAVELTRUNK",3,"thaumacontinuum:hungry_chest","thaumacontinuum:traveling_trunk",costs("motus",4,"spiritus",4,"iter",4,"vacuos",16),"minecraft:iron_ingot","thaumacontinuum:greatwood_planks","thaumacontinuum:golem_wood","thaumacontinuum:greatwood_planks"));
        for (var material:me.zer0m1nd.thaumacont.base.content.GolemMaterial.values()) {
            String path="golem_"+material.name().toLowerCase(java.util.Locale.ROOT);
            var advanced=recipe("ADVANCEDGOLEM",3,"thaumacontinuum:"+path,"thaumacontinuum:"+path,costs("cognitio",8,"sensus",8,"victus",8),"minecraft:redstone","minecraft:glowstone_dust","minecraft:gunpowder","thaumacontinuum:essentia_jar","thaumacontinuum:zombie_brain");
            var result=new JsonObject(); result.addProperty("patch","{advanced:1b}"); advanced.add("result",result);
            recipes.put(path+"_advanced",advanced);
        }
        var alchemy=recipe("COREALCHEMY",2,"thaumacontinuum:golem_core_liquid","thaumacontinuum:golem_core_essentia",costs("praecantatio",15,"aqua",15,"motus",15),"thaumacontinuum:essentia_jar","minecraft:potion","minecraft:potion","minecraft:potion");
        for (int i=1;i<4;i++) alchemy.getAsJsonArray("components").get(i).getAsJsonObject().addProperty("nbt","{Potion:\"minecraft:water\"}");
        recipes.put("golem_core_essentia",alchemy);
        recipes.put("golem_core_sorting",recipe("CORESORTING",3,"thaumacontinuum:zombie_brain","thaumacontinuum:golem_core_sorting",costs("vacuos",16,"permutatio",16,"fames",16,"lucrum",16),"thaumacontinuum:golem_core_fill","minecraft:comparator","thaumacontinuum:golem_core_empty","minecraft:paper"));
        recipes.put("golem_core_lumber",recipe("CORELUMBER",2,"thaumacontinuum:golem_core_harvest","thaumacontinuum:golem_core_lumber",costs("instrumentum",16,"arbor",16,"meto",16),"thaumacontinuum:elemental_axe","minecraft:iron_axe","minecraft:iron_axe","minecraft:iron_axe"));
        recipes.put("golem_core_fish",recipe("COREFISHING",3,"thaumacontinuum:golem_core_harvest","thaumacontinuum:golem_core_fish",costs("aqua",16,"meto",16,"bestia",16),"minecraft:fishing_rod","minecraft:cod","minecraft:pufferfish","minecraft:salmon"));
        recipes.put("golem_core_use",recipe("COREUSE",3,"thaumacontinuum:golem_core_empty","thaumacontinuum:golem_core_use",costs("instrumentum",20,"machina",20,"humanus",20),"minecraft:comparator","minecraft:flint_and_steel","minecraft:shears","minecraft:lever"));
        recipes.put("elemental_sword",recipe("ELEMENTALSWORD",1,"thaumacontinuum:thaumium_sword","thaumacontinuum:elemental_sword",costs("aer",8,"motus",8,"potentia",8),
                "thaumacontinuum:air_shard","thaumacontinuum:air_shard","minecraft:diamond","thaumacontinuum:greatwood_log"));
        recipes.put("elemental_axe",recipe("ELEMENTALAXE",1,"thaumacontinuum:thaumium_axe","thaumacontinuum:elemental_axe",costs("aqua",16,"arbor",8),
                "thaumacontinuum:water_shard","thaumacontinuum:water_shard","minecraft:diamond","thaumacontinuum:greatwood_log"));
        recipes.put("elemental_shovel",recipe("ELEMENTALSHOVEL",1,"thaumacontinuum:thaumium_shovel","thaumacontinuum:elemental_shovel",costs("terra",16,"fabrico",8),
                "thaumacontinuum:earth_shard","thaumacontinuum:earth_shard","minecraft:diamond","thaumacontinuum:greatwood_log"));
        recipes.put("elemental_hoe",recipe("ELEMENTALHOE",1,"thaumacontinuum:thaumium_hoe","thaumacontinuum:elemental_hoe",costs("meto",8,"herba",8,"terra",8),
                "thaumacontinuum:order_shard","thaumacontinuum:entropy_shard","minecraft:diamond","thaumacontinuum:greatwood_log"));
        recipes.put("elemental_pickaxe",recipe("ELEMENTALPICK",1,"thaumacontinuum:thaumium_pickaxe","thaumacontinuum:elemental_pickaxe",costs("ignis",8,"perfodio",8,"sensus",8),
                "thaumacontinuum:fire_shard","thaumacontinuum:fire_shard","minecraft:diamond","thaumacontinuum:greatwood_log"));
        recipes.put("arcane_bore",recipe("ARCANEBORE",4,"minecraft:piston","thaumacontinuum:arcane_bore",costs("potentia",16,"perfodio",32,"machina",32,"vacuos",16,"motus",16),
                "thaumacontinuum:greatwood_planks","thaumacontinuum:greatwood_planks","minecraft:gold_ingot","minecraft:gold_ingot","minecraft:diamond_pickaxe","minecraft:diamond_shovel","thaumacontinuum:air_shard","thaumacontinuum:earth_shard"));
        recipes.put("growth_lamp",recipe("LAMPGROWTH",4,"thaumacontinuum:arcane_lamp","thaumacontinuum:growth_lamp",costs("herba",16,"lux",8,"victus",16),
                "minecraft:gold_ingot","minecraft:bone_meal","thaumacontinuum:earth_shard","minecraft:gold_ingot","minecraft:bone_meal","thaumacontinuum:earth_shard"));
        recipes.put("fertility_lamp",recipe("LAMPFERTILITY",4,"thaumacontinuum:arcane_lamp","thaumacontinuum:fertility_lamp",costs("bestia",16,"victus",16,"lux",8),
                "minecraft:gold_ingot","minecraft:wheat","thaumacontinuum:fire_shard","minecraft:gold_ingot","minecraft:carrot","thaumacontinuum:fire_shard"));
        recipes.put("hover_harness",recipe("HOVERHARNESS",6,"minecraft:leather_chestplate","thaumacontinuum:hover_harness",costs("volatus",32,"potentia",32,"machina",32,"iter",16),
                "thaumacontinuum:air_shard","thaumacontinuum:air_shard","thaumacontinuum:greatwood_planks","thaumacontinuum:greatwood_planks","minecraft:comparator","minecraft:gold_ingot","minecraft:gold_ingot","minecraft:iron_ingot","minecraft:iron_ingot"));
        recipes.put("hover_girdle",recipe("HOVERGIRDLE",8,"thaumacontinuum:mundane_belt","thaumacontinuum:hover_girdle",costs("volatus",16,"potentia",32,"aer",32,"iter",16),
                "thaumacontinuum:air_shard","minecraft:feather","minecraft:gold_ingot","thaumacontinuum:earth_shard","minecraft:feather","minecraft:gold_ingot"));
        recipes.put("traveller_boots",recipe("BOOTSTRAVELLER",1,"minecraft:leather_boots","thaumacontinuum:traveller_boots",costs("volatus",25,"iter",25),
                "thaumacontinuum:air_shard","thaumacontinuum:air_shard","thaumacontinuum:enchanted_fabric","thaumacontinuum:enchanted_fabric","minecraft:feather","#forge:raw_fishes"));
        recipes.put("void_robe_helmet",recipe("ARMORVOIDFORTRESS",6,"thaumacontinuum:void_helmet","thaumacontinuum:void_robe_helmet",costs("metallum",16,"sensus",16,"tutamen",16,"pannus",16,"praecantatio",16,"alienis",16,"vacuos",16),
                "thaumacontinuum:goggles","thaumacontinuum:enchanted_fabric","thaumacontinuum:enchanted_fabric","thaumacontinuum:salis_mundus","thaumacontinuum:enchanted_fabric","thaumacontinuum:enchanted_fabric"));
        for (String part:new String[]{"chestplate","leggings"}) {
            int amount=part.equals("chestplate")?24:20;
            recipes.put("void_robe_"+part,recipe("ARMORVOIDFORTRESS",6,"thaumacontinuum:void_"+part,"thaumacontinuum:void_robe_"+part,costs("metallum",amount,"tutamen",amount,"pannus",amount,"praecantatio",16,"alienis",16,"vacuos",amount),
                    "thaumacontinuum:robe_"+(part.equals("chestplate")?"chest":"legs"),"thaumacontinuum:void_ingot","thaumacontinuum:thaumium_ingot","thaumacontinuum:salis_mundus","thaumacontinuum:enchanted_fabric","minecraft:leather"));
        }
        recipes.put("fortress_helmet",recipe("ARMORFORTRESS",3,"thaumacontinuum:thaumium_helmet","thaumacontinuum:fortress_helmet",costs("metallum",24,"tutamen",16,"praecantatio",16),
                "#forge:ingots/thaumium","#forge:ingots/thaumium","minecraft:gold_ingot","minecraft:gold_ingot","minecraft:emerald"));
        recipes.put("fortress_chestplate",recipe("ARMORFORTRESS",3,"thaumacontinuum:thaumium_chestplate","thaumacontinuum:fortress_chestplate",costs("metallum",24,"tutamen",24,"praecantatio",16),
                "#forge:ingots/thaumium","#forge:ingots/thaumium","#forge:ingots/thaumium","#forge:ingots/thaumium","minecraft:gold_ingot","minecraft:leather"));
        recipes.put("fortress_leggings",recipe("ARMORFORTRESS",3,"thaumacontinuum:thaumium_leggings","thaumacontinuum:fortress_leggings",costs("metallum",24,"tutamen",20,"praecantatio",16),
                "#forge:ingots/thaumium","#forge:ingots/thaumium","#forge:ingots/thaumium","minecraft:gold_ingot","minecraft:leather"));
        recipes.put("fortress_goggles",fortressUpgrade("HELMGOGGLES",5,"{goggles:1b}",costs("sensus",32,"auram",16,"tutamen",16),"minecraft:slime_ball","thaumacontinuum:goggles"));
        recipes.put("fortress_mask_grinning",fortressUpgrade("MASKGRINNINGDEVIL",8,"{mask:0}",costs("cognitio",64,"sano",64,"tutamen",16),
                "#thaumacontinuum:inks","minecraft:iron_ingot","minecraft:leather","thaumacontinuum:shimmerleaf","thaumacontinuum:zombie_brain","minecraft:iron_ingot"));
        recipes.put("fortress_mask_angry",fortressUpgrade("MASKANGRYGHOST",8,"{mask:1}",costs("perditio",64,"mortuus",64,"tutamen",16),
                "minecraft:bone_meal","minecraft:iron_ingot","minecraft:leather","minecraft:poisonous_potato","minecraft:wither_skeleton_skull","minecraft:iron_ingot"));
        recipes.put("fortress_mask_sipping",fortressUpgrade("MASKSIPPINGFIEND",8,"{mask:2}",costs("exanimis",64,"victus",64,"tutamen",16),
                "minecraft:red_dye","minecraft:iron_ingot","minecraft:leather","minecraft:ghast_tear","minecraft:milk_bucket","minecraft:iron_ingot"));
        recipes.put("eldritch_eye",recipe("OCULUS",5,"minecraft:ender_eye","thaumacontinuum:eldritch_eye",
                costs("alienis",64,"vacuos",16,"tenebrae",16,"iter",16),"thaumacontinuum:void_seed","minecraft:gold_ingot"));
        recipes.put("essentia_mirror",recipe("MIRRORESSENTIA",2,"thaumacontinuum:mirrored_glass","thaumacontinuum:essentia_mirror",
                costs("iter",8,"aqua",8,"permutatio",8),"minecraft:iron_ingot","minecraft:iron_ingot","minecraft:iron_ingot","minecraft:ender_pearl"));
        recipes.put("essentia_reservoir",recipe("ESSENTIARESERVOIR",6,"thaumacontinuum:essentia_buffer","thaumacontinuum:essentia_reservoir",
                costs("aqua",8,"vacuos",8,"praecantatio",8,"permutatio",8),"thaumacontinuum:void_ingot","thaumacontinuum:essentia_jar","thaumacontinuum:essentia_jar",
                "thaumacontinuum:void_ingot","thaumacontinuum:essentia_jar","thaumacontinuum:essentia_jar"));
        int silverCost=me.zer0m1nd.thaumacont.base.content.WandParts.Rod.SILVERWOOD.craftCost;
        recipes.put("wand_rod_silverwood",recipe("ROD_silverwood",5,"thaumacontinuum:silverwood_log","thaumacontinuum:wand_rod_silverwood",
                costs("aer",silverCost,"ignis",silverCost,"aqua",silverCost,"terra",silverCost,"ordo",silverCost,"perditio",silverCost,"praecantatio",silverCost),
                "thaumacontinuum:balanced_shard","thaumacontinuum:air_shard","thaumacontinuum:fire_shard","thaumacontinuum:water_shard","thaumacontinuum:earth_shard","thaumacontinuum:order_shard","thaumacontinuum:entropy_shard"));
        recipes.put("vis_amulet",recipe("VISAMULET",6,"thaumacontinuum:mundane_amulet","thaumacontinuum:vis_amulet",costs("auram",24,"potentia",64,"praecantatio",64,"vacuos",24),
                "thaumacontinuum:primal_charm","thaumacontinuum:mixed_crystal_cluster","thaumacontinuum:mixed_crystal_cluster","thaumacontinuum:primal_charm","thaumacontinuum:mixed_crystal_cluster","thaumacontinuum:mixed_crystal_cluster"));
        recipes.put("runic_ring",recipe("RUNICARMOR",3,"thaumacontinuum:mundane_ring","thaumacontinuum:runic_ring",costs("tutamen",10,"praecantatio",25,"potentia",25),
                "thaumacontinuum:primal_charm","thaumacontinuum:amber","thaumacontinuum:enchanted_fabric","thaumacontinuum:nitor","thaumacontinuum:scribing_tools"));
        recipes.put("runic_amulet",recipe("RUNICARMOR",4,"thaumacontinuum:mundane_amulet","thaumacontinuum:runic_amulet",costs("tutamen",20,"praecantatio",35,"potentia",35),
                "thaumacontinuum:primal_charm","thaumacontinuum:amber","thaumacontinuum:enchanted_fabric","thaumacontinuum:nitor","thaumacontinuum:nitor","thaumacontinuum:scribing_tools"));
        recipes.put("runic_girdle",recipe("RUNICARMOR",4,"thaumacontinuum:mundane_belt","thaumacontinuum:runic_girdle",costs("tutamen",30,"praecantatio",50,"potentia",50),
                "thaumacontinuum:primal_charm","thaumacontinuum:amber","thaumacontinuum:enchanted_fabric","thaumacontinuum:nitor","thaumacontinuum:nitor","thaumacontinuum:nitor","thaumacontinuum:scribing_tools"));
        recipes.put("runic_ring_charged",runicUpgrade("RUNICCHARGED",6,"runic_ring","runic_ring_charged","fire",false,"strong_swiftness",costs("tutamen",16,"praecantatio",16,"potentia",64)));
        recipes.put("runic_ring_regen",runicUpgrade("RUNICHEALING",6,"runic_ring","runic_ring_regen","water",false,"long_regeneration",costs("tutamen",16,"praecantatio",16,"aqua",32,"sano",32)));
        recipes.put("runic_amulet_emergency",runicUpgrade("RUNICEMERGENCY",7,"runic_amulet","runic_amulet_emergency","earth",false,"strong_strength",costs("tutamen",20,"praecantatio",35,"terra",32,"vacuos",32)));
        recipes.put("runic_girdle_kinetic",runicUpgrade("RUNICKINETIC",7,"runic_girdle","runic_girdle_kinetic","air",true,"strong_harming",costs("tutamen",33,"praecantatio",55,"aer",64)));
        var runic=recipe("RUNICAUGMENTATION",5,"thaumacontinuum:goggles","thaumacontinuum:goggles",costs("tutamen",16,"praecantatio",16,"potentia",32),"minecraft:diamond","thaumacontinuum:salis_mundus");
        runic.addProperty("mode","runic_augmentation"); recipes.put("runic_augmentation",runic);
        var silverCap=recipe("CAP_silver",4,"thaumacontinuum:wand_cap_silver_inert","thaumacontinuum:wand_cap_silver",
                costs("potentia",8,"auram",4),"thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus");
        silverCap.add("conditions",SilverRecipeConditions.present());recipes.put("wand_cap_silver",silverCap);
        recipes.put("wand_cap_thaumium",recipe("CAP_thaumium",5,"thaumacontinuum:wand_cap_thaumium_inert","thaumacontinuum:wand_cap_thaumium",
                costs("potentia",12,"auram",6),"thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus"));
        recipes.put("wand_cap_void",recipe("CAP_void",8,"thaumacontinuum:wand_cap_void_inert","thaumacontinuum:wand_cap_void",
                costs("potentia",18,"vacuos",18,"alienis",18,"auram",18),"thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus","thaumacontinuum:salis_mundus"));
        String[][] rods={{"obsidian","obsidian","terra","tenebrae","earth"},{"ice","ice","aqua","gelum","water"},
                {"quartz","quartz_block","ordo","vitreus","order"},{"reed","sugar_cane","aer","motus","air"},
                {"blaze","blaze_rod","ignis","bestia","fire"},{"bone","bone","perditio","exanimis","entropy"}};
        for (var rod:rods) recipes.put("wand_rod_"+rod[0],recipe("ROD_"+rod[0],3,"minecraft:"+rod[1],"thaumacontinuum:wand_rod_"+rod[0],
                costs(rod[2],12,"praecantatio",6,rod[3],6),"thaumacontinuum:balanced_shard","thaumacontinuum:"+rod[4]+"_shard"));
        recipes.put("staff_rod_primal",recipe("ROD_primal_staff",8,"thaumacontinuum:wand_rod_silverwood","thaumacontinuum:staff_rod_primal",
                costs("aer",32,"ignis",32,"aqua",32,"terra",32,"ordo",32,"perditio",32,"praecantatio",64),
                "thaumacontinuum:primal_charm","thaumacontinuum:wand_rod_obsidian","thaumacontinuum:wand_rod_ice","thaumacontinuum:wand_rod_quartz",
                "thaumacontinuum:primal_charm","thaumacontinuum:wand_rod_reed","thaumacontinuum:wand_rod_blaze","thaumacontinuum:wand_rod_bone"));
        recipes.put("focus_hellbat",recipe("FOCUSHELLBAT",3,"minecraft:magma_cream","thaumacontinuum:focus_hellbat",
                costs("ignis",25,"aer",15,"bestia",15,"perditio",25),"minecraft:quartz","thaumacontinuum:fire_shard","minecraft:quartz","thaumacontinuum:air_shard","minecraft:quartz","thaumacontinuum:entropy_shard"));
        recipes.put("focus_portable_hole",recipe("FOCUSPORTABLEHOLE",3,"minecraft:ender_pearl","thaumacontinuum:focus_portable_hole",
                costs("iter",25,"alienis",10,"permutatio",10,"perditio",25),"minecraft:quartz","thaumacontinuum:earth_shard","minecraft:quartz","thaumacontinuum:air_shard","minecraft:quartz","thaumacontinuum:entropy_shard"));
        recipes.put("focus_warding",recipe("FOCUSWARDING",4,"minecraft:nether_star","thaumacontinuum:focus_warding",
                costs("terra",25,"tutamen",25,"ordo",25,"cognitio",10),"thaumacontinuum:quicksilver","thaumacontinuum:earth_shard","minecraft:quartz","thaumacontinuum:order_shard",
                "thaumacontinuum:quicksilver","thaumacontinuum:earth_shard","minecraft:quartz","thaumacontinuum:order_shard"));
        recipes.put("wand_pedestal",recipe("WANDPED",3,"thaumacontinuum:arcane_pedestal","thaumacontinuum:wand_pedestal",
                costs("auram",10,"praecantatio",15,"permutatio",15),"#forge:ingots/gold","minecraft:diamond","thaumacontinuum:primal_charm","minecraft:diamond"));
        recipes.put("wand_pedestal_focus",recipe("WANDPEDFOC",4,"minecraft:comparator","thaumacontinuum:wand_pedestal_focus",
                costs("ordo",10,"praecantatio",15,"permutatio",10),"thaumacontinuum:earth_shard","thaumacontinuum:vis_filter","thaumacontinuum:earth_shard","thaumacontinuum:vis_filter",
                "thaumacontinuum:earth_shard","thaumacontinuum:vis_filter","thaumacontinuum:earth_shard","thaumacontinuum:vis_filter"));
        recipes.put("advanced_node_stabilizer",recipe("NODESTABILIZERADV",10,"thaumacontinuum:node_stabilizer","thaumacontinuum:advanced_node_stabilizer",
                costs("auram",32,"praecantatio",16,"ordo",16,"potentia",16),"thaumacontinuum:nitor","minecraft:redstone_block","thaumacontinuum:alumentum","minecraft:redstone_block",
                "thaumacontinuum:nitor","minecraft:redstone_block","thaumacontinuum:alumentum","minecraft:redstone_block"));
        InfusionEnchantmentRecipes.addTo(recipes);
        var writes=new ArrayList<CompletableFuture<?>>(); int order=0;
        for (var entry:recipes.entrySet()) {
            entry.getValue().addProperty("legacy_order",order++);
            writes.add(DataProvider.saveStable(cache,entry.getValue(),output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("thaumacontinuum/recipes/infusion/"+entry.getKey()+".json")));
        }
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }
    private static JsonObject recipe(String research,int instability,String center,String result,Map<String,Integer> amounts,String... components) {
        var json=new JsonObject(); json.addProperty("type","thaumacontinuum:infusion"); json.addProperty("research",research); json.addProperty("instability",instability);
        json.add("center",ingredient(center)); var output=new JsonObject(); output.addProperty("item",result); json.add("result",output);
        var costs=new JsonObject(); amounts.forEach(costs::addProperty); json.add("aspects",costs);
        var parts=new JsonArray(); for (String component:components) parts.add(ingredient(component)); json.add("components",parts); return json;
    }
    private static JsonObject fortressUpgrade(String research,int instability,String patch,Map<String,Integer> costs,String... components) {
        var json=recipe(research,instability,"thaumacontinuum:fortress_helmet","thaumacontinuum:fortress_helmet",costs,components);
        json.getAsJsonObject("center").addProperty("damage",-1);
        if (research.equals("HELMGOGGLES")) json.getAsJsonArray("components").get(1).getAsJsonObject().addProperty("damage",-1);
        var output=new JsonObject(); output.addProperty("patch",patch); json.add("result",output); return json;
    }
    private static JsonObject ingredient(String id) {
        var match=new JsonObject(); match.addProperty(id.startsWith("#") ? "tag" : "item",id.startsWith("#") ? id.substring(1) : id);
        var json=new JsonObject(); json.add("ingredient",match);
        if (id.equals("#thaumacontinuum:inks")) { json.addProperty("exact",true); json.addProperty("damage",-1); }
        if (id.equals("thaumacontinuum:scribing_tools")) json.addProperty("damage",0); return json;
    }
    private static JsonObject runicUpgrade(String research,int instability,String center,String result,String shard,boolean splash,String potion,Map<String,Integer> aspects) {
        var json=recipe(research,instability,"thaumacontinuum:"+center,"thaumacontinuum:"+result,aspects,"thaumacontinuum:balanced_shard","thaumacontinuum:"+shard+"_shard","thaumacontinuum:"+shard+"_shard",
                splash ? "minecraft:splash_potion" : "minecraft:potion","thaumacontinuum:"+shard+"_shard","thaumacontinuum:"+shard+"_shard");
        var tag=new net.minecraft.nbt.CompoundTag(); tag.putString("Potion","minecraft:"+potion);
        json.getAsJsonArray("components").get(3).getAsJsonObject().addProperty("nbt",tag.toString()); return json;
    }
    private static Map<String,Integer> costs(Object... entries) {
        var result=new LinkedHashMap<String,Integer>(); for (int index=0;index<entries.length;index+=2) result.put((String)entries[index],(Integer)entries[index+1]); return result;
    }
    @Override public String getName() { return "Thauma Continuum infusion recipes"; }
}
