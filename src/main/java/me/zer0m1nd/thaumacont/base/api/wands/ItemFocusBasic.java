package me.zer0m1nd.thaumacont.base.api.wands;

/** Extend this class, register the item with Forge, then supply casting and upgrade choices. */
public abstract class ItemFocusBasic extends me.zer0m1nd.thaumacont.base.content.WandFocusItem {
    public int getUpgradeLevel(net.minecraft.world.item.ItemStack focus,String key) { return upgradeLevel(focus,me.zer0m1nd.thaumacont.base.content.FocusUpgrade.require(key).id); }
}
