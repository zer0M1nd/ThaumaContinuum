package me.zer0m1nd.thaumacont.base.research;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemStackAspects;
import me.zer0m1nd.thaumacont.base.aspect.item.PotionAspects;

/** Keep existing legacy identities; modern-only objects receive stable, disjoint registry identities. */
public  class ScanIdentity {
    public static final String EMPTY_ICON="_empty";
    private ScanIdentity() {}
    public static String item(ItemStack stack) {
        return item(stack,me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectAccess.SERVER);
    }
    public static String item(ItemStack stack,me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectAccess access) {
        var custom=me.zer0m1nd.thaumacont.base.api.aspects.ItemAspectProviders.scanIdentity(stack);
        if(custom.isPresent())return custom.get();
        if(PotionAspects.isModernPotionItem(stack)&&access.potionKey(stack).isEmpty())return PotionAspects.modernIdentity(stack);
        var legacy=ItemStackAspects.scanHash(stack,access);
        return legacy.isPresent()?Integer.toString(legacy.getAsInt()):"modern:item:"+ForgeRegistries.ITEMS.getKey(stack.getItem());
    }
}
