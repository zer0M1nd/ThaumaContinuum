package me.zer0m1nd.thaumacont.base.api;

public interface IVisDiscountGear extends me.zer0m1nd.thaumacont.base.content.VisDiscountGear {
    int getVisDiscount(net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player,me.zer0m1nd.thaumacont.base.api.aspects.Aspect aspect);
    @Override default int visDiscount(net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.player.Player player,me.zer0m1nd.thaumacont.base.aspect.Aspect aspect) { return getVisDiscount(stack,player,me.zer0m1nd.thaumacont.base.api.aspects.Aspect.wrap(aspect)); }
}
