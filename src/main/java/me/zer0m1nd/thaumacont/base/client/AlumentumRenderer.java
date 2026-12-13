package me.zer0m1nd.thaumacont.base.client;

/** The old projectile body was invisible; particles and its small shadow supply its appearance. */
public  class AlumentumRenderer extends net.minecraft.client.renderer.entity.EntityRenderer<me.zer0m1nd.thaumacont.base.content.AlumentumEntity> {
    public AlumentumRenderer(net.minecraft.client.renderer.entity.EntityRendererProvider.Context context) { super(context); shadowRadius=.1f; }
    @Override public net.minecraft.resources.ResourceLocation getTextureLocation(me.zer0m1nd.thaumacont.base.content.AlumentumEntity entity) { return net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:textures/item/alumentum.png"); }
}
