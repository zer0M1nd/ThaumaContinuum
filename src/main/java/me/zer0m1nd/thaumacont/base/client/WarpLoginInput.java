package me.zer0m1nd.thaumacont.base.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import me.zer0m1nd.thaumacont.base.network.FirstGameplayInput;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;

@Mod.EventBusSubscriber(modid = "thaumacontinuum", value = Dist.CLIENT)
public final class WarpLoginInput {
    private static boolean sent;

    private WarpLoginInput() {}

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn event) { sent = false; }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (!sent && event.getAction() == GLFW.GLFW_PRESS)
            pressed(InputConstants.getKey(event.getKey(), event.getScanCode()));
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Pre event) {
        if (!sent && event.getAction() == GLFW.GLFW_PRESS)
            pressed(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
    }

    private static void pressed(InputConstants.Key key) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null || !mc.mouseHandler.isMouseGrabbed()) return;
        var options = mc.options;
        if (options.keyUp.isActiveAndMatches(key) || options.keyDown.isActiveAndMatches(key)
                || options.keyLeft.isActiveAndMatches(key) || options.keyRight.isActiveAndMatches(key)
                || options.keyJump.isActiveAndMatches(key) || options.keyShift.isActiveAndMatches(key)
                || options.keySprint.isActiveAndMatches(key) || options.keyAttack.isActiveAndMatches(key)
                || options.keyUse.isActiveAndMatches(key)) {
            TCNetwork.CHANNEL.sendToServer(new FirstGameplayInput());
            sent = true;
        }
    }
}
