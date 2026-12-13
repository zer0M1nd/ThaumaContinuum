package me.zer0m1nd.thaumacont.base.api.wands;

public  class WandCap {
    private WandCap() {}
    public static me.zer0m1nd.thaumacont.base.content.WandParts.Cap get(String id) { return me.zer0m1nd.thaumacont.base.content.WandParts.Cap.require(id); }
}
