package me.zer0m1nd.thaumacont.base.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class RetainedIngredientLabel {
    private RetainedIngredientLabel() {}

    public static void draw(GuiGraphics graphics, int x, int y) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 1, y + 1, 200);
        pose.scale(.65f, .65f, 1);
        graphics.drawString(Minecraft.getInstance().font, "NC", 0, 0, 0xff66ff99);
        pose.popPose();
    }

    public static Component tooltip() {
        return Component.translatable("thaumacontinuum.book.not_consumed").withStyle(ChatFormatting.GREEN);
    }
}
