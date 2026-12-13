package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.network.PackDataPacket;
import me.zer0m1nd.thaumacont.base.api.data.PackDataTable;

@Mod.EventBusSubscriber(modid = "thaumacontinuum", value = Dist.CLIENT)
public final class ClientPackData {
    private ClientPackData() {}

    public static void receive(PackDataPacket packet, Connection connection) {
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null || listener.getConnection() != connection) return;
        PackDataTable.all().stream().filter(t -> t.directory().equals(packet.directory()) && t.synchronizedToClient())
                .findFirst().ifPresent(t -> t.acceptServerRows(packet.rows()));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        PackDataTable.all().forEach(PackDataTable::clearClient);
    }
}
