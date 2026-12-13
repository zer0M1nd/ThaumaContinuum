package me.zer0m1nd.thaumacont.base.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Rebuild cached chunk meshes when the local glow setting changes. */
@Mod.EventBusSubscriber(modid="thaumacontinuum",value=Dist.CLIENT)
public  class TaintVisualPreference {
    private static Boolean previous;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(mc.level==null){previous=null;return;}
        boolean value=me.zer0m1nd.thaumacont.base.config.TCConfig.CLIENT.glowingTaint.get();
        if(previous!=null&&previous!=value)mc.levelRenderer.allChanged();
        previous=value;
    }
}
