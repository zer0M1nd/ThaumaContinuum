package me.zer0m1nd.thaumacont.base.api;

public interface IRunicArmor extends me.zer0m1nd.thaumacont.base.content.RunicGear {
    int getRunicCharge(net.minecraft.world.item.ItemStack stack);
    @Override default int intrinsicRunicCharge(net.minecraft.world.item.ItemStack stack) { return getRunicCharge(stack); }
}
