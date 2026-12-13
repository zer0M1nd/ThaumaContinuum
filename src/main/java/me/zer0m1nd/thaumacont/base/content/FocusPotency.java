package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

/** Fractional power stays continuous until an effect requires an indivisible count. */
public class FocusPotency {
    // Non-damage foci can opt into discrete potency when they have no effect channel of their own.
    private static class Tags {
        static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> POTENCY_SCALED =
            net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:self_cast_potency_foci"));
    }
    public static float bonus(LivingEntity entity) {
        if (entity == null || !entity.getAttributes().hasAttribute(TCAttributes.POTENCY.get())) return 0;
        float bonus = (float) entity.getAttributeValue(TCAttributes.POTENCY.get());
        var context = me.zer0m1nd.thaumacont.base.api.wands.WandCasting.current();
        if (context != null && context.request().player() == entity && context.focus().is(Tags.POTENCY_SCALED))
            bonus += me.zer0m1nd.thaumacont.base.api.wands.SpellContext.current().virtualPotency();
        return bonus;
    }
    public static int discrete(float amount, RandomSource random) {
        if (!Float.isFinite(amount) || amount <= 0) return 0;
        int whole = (int) amount;
        float fraction = amount - whole;
        return whole + (fraction > 0 && random.nextFloat() < fraction ? 1 : 0);
    }
}
