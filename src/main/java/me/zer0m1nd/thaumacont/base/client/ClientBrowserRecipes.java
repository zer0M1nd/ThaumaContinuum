package me.zer0m1nd.thaumacont.base.client;
import java.util.*;
import net.minecraft.network.Connection;
import net.minecraft.client.Minecraft;
import me.zer0m1nd.thaumacont.base.network.BrowserRecipesPacket;
import me.zer0m1nd.thaumacont.base.research.BrowserRecipe;
/** Optional JEI attaches a consumer; the common network remains usable without JEI. */
public class ClientBrowserRecipes {
    /** Incremented by the existing login/datapack synchronization packet, including aspect-only reloads. */
    public static int dataVersion;
    public static java.util.function.Consumer<BrowserRecipesPacket> receiver=packet->{};
    public static void receive(BrowserRecipesPacket packet,Connection source){var mc=Minecraft.getInstance();if(mc.getConnection()!=null&&mc.getConnection().getConnection()==source)receiver.accept(packet);}
}
