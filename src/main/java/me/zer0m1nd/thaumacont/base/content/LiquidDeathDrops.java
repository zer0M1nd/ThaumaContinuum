package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

@Mod.EventBusSubscriber(modid="thaumacontinuum")
public  class LiquidDeathDrops {
    public static final ResourceKey<DamageType> DISSOLVE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("thaumacontinuum:dissolve"));
    private LiquidDeathDrops() {}
    public static DamageSource source(Level level) { return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DISSOLVE)); }
    public static java.util.List<ItemStack> crystals(AspectAmounts aspects,RandomSource random) {
        var result=new java.util.ArrayList<ItemStack>();
        for (var aspect:aspects.aspects()) {
            int amount=aspects.amount(aspect); if (amount<=0 || random.nextFloat()>=.5f) continue;
            me.zer0m1nd.thaumacont.base.api.aspects.EntityEssentia.dropStacks(TCItems.ESSENCE_CRYSTAL.get().of(aspect,1),
                    Math.max(1,(1+random.nextInt(amount))/2),result::add);
        }
        return result;
    }
    public static void drops(LivingDropsEvent event) {
        var entity=event.getEntity(); if (entity.level().isClientSide || !event.getSource().is(DISSOLVE)) return;
        LegacyEntityDrops.addTable(event,"legacy_mob_bonus/dissolution");
    }
}
