package me.zer0m1nd.thaumacont.base.api;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
/** Main facade. Definitions/recipes/loot/tags use JSON; runtime integration uses the contracts in this package. */
public  class ThaumaContinuumApi {
    public static final int API_VERSION=1;
    private static final Map<ResourceLocation,Integer> CRAFTING_WARP=new LinkedHashMap<>();
    private ThaumaContinuumApi() {}
    public static synchronized void addWarpToItem(ResourceLocation item,int amount) {
        if(amount<0)throw new IllegalArgumentException("Negative crafting warp");CRAFTING_WARP.put(item,amount);
    }
    public static OptionalInt craftingWarp(ItemStack stack) {
        var value=CRAFTING_WARP.get(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()));return value==null?OptionalInt.empty():OptionalInt.of(value);
    }
    public static me.zer0m1nd.thaumacont.base.aspect.AspectCatalog aspects() { return me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog(); }
    public static me.zer0m1nd.thaumacont.base.research.ResearchCatalog research() { return me.zer0m1nd.thaumacont.base.research.ResearchCatalogs.catalog(); }
    public static ItemStack createWand(String rod,String cap,boolean sceptre,boolean charged) {
        return ((me.zer0m1nd.thaumacont.base.content.CastingWandItem)me.zer0m1nd.thaumacont.base.content.TCItems.CASTING_WAND.get()).create(me.zer0m1nd.thaumacont.base.content.WandParts.Rod.require(rod),me.zer0m1nd.thaumacont.base.content.WandParts.Cap.require(cap),sceptre,charged);
    }
}
