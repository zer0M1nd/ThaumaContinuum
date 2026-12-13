package me.zer0m1nd.thaumacont.base.content;

public  class FocalManipulatorItem extends net.minecraft.world.item.BlockItem {
    public FocalManipulatorItem() { super(TCArcane.FOCAL_BLOCK.get(), new Properties()); }
    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return me.zer0m1nd.thaumacont.base.client.FocalManipulatorRenderer.itemRenderer();
            }
        });
    }
}
