package me.zer0m1nd.thaumacont.base.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import net.minecraft.network.FriendlyByteBuf;
import me.zer0m1nd.thaumacont.base.api.data.PackDataTable;

public record PackDataPacket(String directory, JsonArray rows) {
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(directory, 256);
        buffer.writeUtf(rows.toString(), PackDataTable.MAX_SYNC_CHARS);
    }

    public static PackDataPacket decode(FriendlyByteBuf buffer) {
        return new PackDataPacket(buffer.readUtf(256),
                JsonParser.parseString(buffer.readUtf(PackDataTable.MAX_SYNC_CHARS)).getAsJsonArray());
    }
}
