package me.zer0m1nd.thaumacont.base.api.visnet;

public  class VisNetHandler {
    private VisNetHandler() {}
    public static void register(VisEndpoint endpoint){me.zer0m1nd.thaumacont.base.content.VisNetwork.register(endpoint);}
    public static void unregister(VisEndpoint endpoint){me.zer0m1nd.thaumacont.base.content.VisNetwork.unregister(endpoint);}
    public static void refresh(VisEndpoint endpoint){me.zer0m1nd.thaumacont.base.content.VisNetwork.refresh(endpoint);}
    public static VisEndpoint parent(VisEndpoint endpoint){return me.zer0m1nd.thaumacont.base.content.VisNetwork.parent(endpoint);}
    public static VisEndpoint root(VisEndpoint endpoint){return me.zer0m1nd.thaumacont.base.content.VisNetwork.root(endpoint);}
    public static int consume(VisEndpoint endpoint,me.zer0m1nd.thaumacont.base.api.aspects.Aspect aspect,int amount){return me.zer0m1nd.thaumacont.base.content.VisNetwork.consume(endpoint,aspect.unwrap(),amount);}
    /** Amounts are hundredths of one vis point, matching the runtime network. */
    public static int drainVis(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,me.zer0m1nd.thaumacont.base.api.aspects.Aspect aspect,int amount) { return me.zer0m1nd.thaumacont.base.content.VisNetwork.drain(level,pos,aspect.unwrap(),amount); }
}
