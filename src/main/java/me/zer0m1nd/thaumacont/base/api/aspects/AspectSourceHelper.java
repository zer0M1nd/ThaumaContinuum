package me.zer0m1nd.thaumacont.base.api.aspects;

public  class AspectSourceHelper {
    private AspectSourceHelper() {}
    public static me.zer0m1nd.thaumacont.base.content.EssentiaVessel phialVessel(net.minecraft.world.level.block.entity.BlockEntity entity,me.zer0m1nd.thaumacont.base.aspect.Aspect requested) {
        if(entity instanceof me.zer0m1nd.thaumacont.base.content.EssentiaVessel vessel)return vessel;
        if(!(entity instanceof IAspectContainer container))return null;
        var selected=requested!=null?requested:container.getAspects().unwrap().aspects().stream()
                .filter(aspect->container.contains(aspect,8)).findFirst().orElse(null);
        if(selected==null)return null;
        return new me.zer0m1nd.thaumacont.base.content.EssentiaVessel() {
            public me.zer0m1nd.thaumacont.base.aspect.Aspect aspect(){return selected;}
            public int amount(){return container.getAspects().unwrap().amount(selected);}
            public int capacity(){return container.capacity(selected);}
            public boolean accepts(me.zer0m1nd.thaumacont.base.aspect.Aspect aspect){return container.accepts(aspect);}
            public boolean acceptsPhials(){return true;}
            public boolean contains(me.zer0m1nd.thaumacont.base.aspect.Aspect aspect,int amount){return container.contains(aspect,amount);}
            public boolean takeFromContainer(me.zer0m1nd.thaumacont.base.aspect.Aspect aspect,int amount){return container.takeFromContainer(aspect,amount);}
            public int addToContainer(me.zer0m1nd.thaumacont.base.aspect.Aspect aspect,int amount){return container.addToContainer(aspect,amount);}
        };
    }
    public static boolean drainEssentia(net.minecraft.world.level.block.entity.BlockEntity consumer,Aspect aspect,net.minecraft.core.Direction direction,int range) { return me.zer0m1nd.thaumacont.base.content.EssentiaSources.drain(consumer,aspect.unwrap(),direction,range,false).isPresent(); }
    public static boolean findEssentia(net.minecraft.world.level.block.entity.BlockEntity consumer,Aspect aspect,net.minecraft.core.Direction direction,int range) { return me.zer0m1nd.thaumacont.base.content.EssentiaSources.contains(consumer,aspect.unwrap(),direction,range); }
    public static void refresh(net.minecraft.world.level.block.entity.BlockEntity consumer) { me.zer0m1nd.thaumacont.base.content.EssentiaSources.refresh(consumer); }
}
