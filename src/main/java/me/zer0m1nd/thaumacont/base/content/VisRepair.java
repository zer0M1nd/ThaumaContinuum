package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemAspects;

@Mod.EventBusSubscriber(modid = "thaumacontinuum")
public  class VisRepair {
    private VisRepair() {}
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.isCreative() || player.tickCount % 40 != 0) return;
        for (int slot = 0; slot < 9; slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.is(LegacyRepairEnchantment.HOTBAR)
                    || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.api.IRepairable item && item.allowHotbarRepair()) repair(stack, player);
        }
        for (var stack : player.getArmorSlots()) repair(stack, player);
    }
    public static void repair(ItemStack stack, ServerPlayer player) {
        if (!LegacyRepairEnchantment.eligible(stack) || !stack.isDamaged()) return;
        int level = stack.getEnchantmentLevel(TCEnchantments.REPAIR.get()); if (level <= 0) return;
        // TC4 uses object tags here, without equipment or enchantment scan bonuses.
        var base = ItemAspects.baseSession().base(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString()).orElse(null);
        if (base == null || base.isEmpty()) return;
        int restored = Math.min(level, stack.getDamageValue());
        var costs = costs(TCAspects.catalog(), base, level, restored);
        if ((!(stack.getItem() instanceof RepairableItem repair) || repair.beforeVisRepair(stack, player, level))
                && WandInventory.consumeRepair(player, costs.view())) stack.setDamageValue(stack.getDamageValue() - restored);
    }
    public static AspectAmounts costs(AspectCatalog catalog, AspectAmounts base, int level) {
        return costs(catalog, base, level, level);
    }
    public static AspectAmounts costs(AspectCatalog catalog, AspectAmounts base, int level, int restored) {
        var result = new AspectAmounts();
        if (level <= 0 || restored <= 0) return result;
        catalog.toPrimals(base, AspectCatalog.Reduction.SUM).view().forEach((aspect, amount) -> result.merge(aspect, LegacyEnchantmentRules.primalRepairCost(amount, level, restored)));
        return result;
    }
}
