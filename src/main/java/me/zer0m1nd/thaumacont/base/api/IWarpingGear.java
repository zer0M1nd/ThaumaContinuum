package me.zer0m1nd.thaumacont.base.api;

public interface IWarpingGear extends me.zer0m1nd.thaumacont.base.content.WarpingGear {
    int getWarp(net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player);
    @Override default int warp(net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player) { return getWarp(stack,player); }
}
