package me.zer0m1nd.thaumacont.base.api.aspects;

import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.config.TCConfig;

/** Apply once to an actual creature yield, after its mechanism has rolled its normal reward. */
public final class EntityEssentia {
    private EntityEssentia() {}
    public static int amount(long original) {
        int factor = TCConfig.SERVER.entityEssentiaMultiplier.get();
        return original <= 0 || factor == 0 ? 0 : (int)Math.min(Integer.MAX_VALUE, Math.min(original, Integer.MAX_VALUE) * factor);
    }
    public static void dropStacks(ItemStack unit, int original, Consumer<ItemStack> output) {
        if (unit.isEmpty()) return;
        for (int remaining = amount(original); remaining > 0;) {
            int count = Math.min(remaining, unit.getMaxStackSize());
            output.accept(unit.copyWithCount(count));
            remaining -= count;
        }
    }
}
