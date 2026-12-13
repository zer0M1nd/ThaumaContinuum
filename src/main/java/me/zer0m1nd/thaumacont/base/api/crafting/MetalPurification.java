package me.zer0m1nd.thaumacont.base.api.crafting;

/** Query after item tags bind, when generating optional addon recipes. */
public final class MetalPurification {
    private MetalPurification() {}
    public static boolean provided(String material) {return me.zer0m1nd.thaumacont.base.content.MetalAlchemy.ownsPurification(material);}
    public static boolean hasTransmutation(String material) {return me.zer0m1nd.thaumacont.base.content.MetalAlchemy.ownsTransmutation(material);}
}
