package me.zer0m1nd.thaumacont.base.content;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "thaumacontinuum")
public final class WarpLoginProtection {
    // Respawning replaces the player entity but keeps its play connection.
    private static final Set<ServerGamePacketListenerImpl> waiting = Collections.newSetFromMap(new WeakHashMap<>());

    private WarpLoginProtection() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) waiting.add(player.connection);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) waiting.remove(player.connection);
    }

    public static boolean isWaiting(ServerPlayer player) {
        return waiting.contains(player.connection);
    }

    public static void firstInput(ServerPlayer player) {
        if (player != null && waiting.remove(player.connection)) {
            MinecraftForge.EVENT_BUS.post(new FirstInputEvent(player));
        }
    }

    public static final class FirstInputEvent extends PlayerEvent {
        private FirstInputEvent(ServerPlayer player) { super(player); }
    }
}
