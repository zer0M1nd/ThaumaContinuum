package me.zer0m1nd.thaumacont.base.content;

import java.util.function.Consumer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class CultistBannerItem extends LegacyWoodBlockItem {
    public CultistBannerItem(Block block) { super(block,new Properties()); }
    @Override public String getDescriptionId(net.minecraft.world.item.ItemStack stack) {
        int color=CultistBannerBlockEntity.color(stack.getTag());
        return color<0?super.getDescriptionId(stack):"block.thaumacontinuum.cultist_banner."+color;
    }
    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return me.zer0m1nd.thaumacont.base.client.CultistBannerRenderer.itemRenderer();
            }
        });
    }
}
