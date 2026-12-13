package me.zer0m1nd.thaumacont.base.network;
import net.minecraft.network.FriendlyByteBuf;
public record InventoryScanPacket(int menu,int slot) {
    public void encode(FriendlyByteBuf b){b.writeVarInt(menu);b.writeVarInt(slot);}
    public static InventoryScanPacket decode(FriendlyByteBuf b){return new InventoryScanPacket(b.readVarInt(),b.readVarInt());}
    public void handle(net.minecraft.server.level.ServerPlayer p){me.zer0m1nd.thaumacont.base.research.InventoryScanning.request(p,menu,slot);}
}
