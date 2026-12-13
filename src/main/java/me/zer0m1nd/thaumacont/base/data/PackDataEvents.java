package me.zer0m1nd.thaumacont.base.data;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import me.zer0m1nd.thaumacont.base.network.PackDataPacket;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;
import me.zer0m1nd.thaumacont.base.api.data.PackDataProblems;
import me.zer0m1nd.thaumacont.base.api.data.PackDataTable;

@Mod.EventBusSubscriber(modid = "thaumacontinuum")
public final class PackDataEvents {
    private PackDataEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void reload(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) resources ->
                PackDataTable.all().forEach(table -> table.reload(resources)));
    }

    @SubscribeEvent
    public static void sync(OnDatapackSyncEvent event) {
        for (var table : PackDataTable.all()) {
            if (!table.synchronizedToClient()) continue;
            var packet = new PackDataPacket(table.directory(), table.networkRows());
            if (event.getPlayer() != null) {
                TCNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
            } else {
                event.getPlayerList().getPlayers().forEach(p -> TCNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet));
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        for (var table : PackDataTable.all()) {
            table.clearServer();
            PackDataProblems.replace(table.directory(), java.util.List.of());
        }
    }
}
