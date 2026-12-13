package me.zer0m1nd.thaumacont.base.aspect.item;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.content.EssentiaJarItem;
import me.zer0m1nd.thaumacont.base.content.EssentiaPhialItem;
import me.zer0m1nd.thaumacont.base.content.StoredAspectItem;

final class ContainerItemAspects {
    private static final TagKey<Item> CONTAINERS = ItemTags.create(ResourceLocation.parse("thaumacontinuum:essentia_containers"));

    private ContainerItemAspects() {}

    /** A label or a legacy zero-amount entry leaves the shell empty. */
    static StackAspectBonuses.Split filled(ItemStack stack) {
        var item = stack.getItem();
        if (!(item instanceof StoredAspectItem container)
                || !(item instanceof EssentiaJarItem || item instanceof EssentiaPhialItem || stack.is(CONTAINERS))) return null;
        var contents = new AspectAmounts();
        container.storedAspects(stack).view().forEach((aspect, amount) -> {
            if (amount > 0) contents.add(aspect, amount);
        });
        return contents.isEmpty() ? null : new StackAspectBonuses.Split(new AspectAmounts(), contents);
    }
}
