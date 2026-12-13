package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;

/** Whole percentage points, before the wand cap and focus modifiers. */
public interface VisDiscountGear {
    int visDiscount(ItemStack stack, Player wearer, Aspect aspect);
}
