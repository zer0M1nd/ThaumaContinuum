package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.content.CastingWandItem;
import me.zer0m1nd.thaumacont.base.content.WandParts;
import me.zer0m1nd.thaumacont.base.network.FocusChangePacket;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;

@Mod.EventBusSubscriber(modid = "thaumacontinuum", value = Dist.CLIENT)
public  class WandKeys {
    public static KeyMapping CHANGE_FOCUS;
    public static KeyMapping CHANGE_AREA;
    private WandKeys() {}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        var mc = Minecraft.getInstance(); var player = mc.player;
        if (player == null || mc.screen != null) return;
        var bellHand=player.getMainHandItem().getItem() instanceof me.zer0m1nd.thaumacont.base.content.GolemBellItem?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
        if (player.getItemInHand(bellHand).getItem() instanceof me.zer0m1nd.thaumacont.base.content.GolemBellItem) {
            if (CHANGE_FOCUS.isDown() && CHANGE_FOCUS.getKey().equals(mc.options.keySwapOffhand.getKey()))
                while (mc.options.keySwapOffhand.consumeClick()) {}
            while (CHANGE_FOCUS.consumeClick()) TCNetwork.CHANNEL.sendToServer(new me.zer0m1nd.thaumacont.base.network.GolemBellResetPacket(bellHand));
        }
        var shovelHand=player.getMainHandItem().getItem() instanceof me.zer0m1nd.thaumacont.base.content.ElementalShovelItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (player.getItemInHand(shovelHand).getItem() instanceof me.zer0m1nd.thaumacont.base.content.ElementalShovelItem) {
            while (CHANGE_AREA.consumeClick()) TCNetwork.CHANNEL.sendToServer(new me.zer0m1nd.thaumacont.base.network.WandAreaPacket(shovelHand));
        }
        var hand = player.getMainHandItem().getItem() instanceof CastingWandItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var wand = player.getItemInHand(hand);
        if (!(wand.getItem() instanceof CastingWandItem casting) || casting.isSceptre(wand)) return;
        while (CHANGE_AREA.consumeClick()) TCNetwork.CHANNEL.sendToServer(new me.zer0m1nd.thaumacont.base.network.WandAreaPacket(hand));
        if (CHANGE_FOCUS.isDown() && CHANGE_FOCUS.getKey().equals(mc.options.keySwapOffhand.getKey()))
            while (mc.options.keySwapOffhand.consumeClick()) {} // A user-bound focus key takes precedence while holding a wand.
        while (CHANGE_FOCUS.consumeClick()) {
            if (casting.isVirtualConduit(wand)) continue;
            if (player.isShiftKeyDown()) TCNetwork.CHANNEL.sendToServer(new FocusChangePacket(hand, "REMOVE"));
            else mc.setScreen(new FocusRadialScreen(hand, wand));
        }
    }
}
