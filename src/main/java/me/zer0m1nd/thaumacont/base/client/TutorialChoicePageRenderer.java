package me.zer0m1nd.thaumacont.base.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.api.client.ResearchPageRenderers;

/** Interactive choice page with two stacked vanilla MC buttons and a bottom settings hint. */
public final class TutorialChoicePageRenderer implements ResearchPageRenderers.Renderer {
    public static final ResourceLocation ID = ResourceLocation.parse("thaumacontinuum:tutorial_choice");
    private static final ResourceLocation WIDGETS = ResourceLocation.parse("minecraft:textures/gui/widgets.png");
    private static final int BUTTON_WIDTH = 116;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 14;

    private final boolean guidesMode;

    public TutorialChoicePageRenderer(JsonObject data) {
        String mode = data != null && data.has("mode") ? data.get("mode").getAsString() : "tutorials";
        this.guidesMode = "guides".equals(mode);
    }

    private record Layout(int bx, int topY, int bottomY, int hintY) {}

    private Layout layout(ResearchPageRenderers.Bounds bounds, int hintHeight) {
        int bx = bounds.x() + (bounds.width() - BUTTON_WIDTH) / 2;
        int hintY = bounds.y() + bounds.height() - hintHeight - 4;
        int buttonAreaTop = bounds.y() + 12;
        int buttonAreaBottom = Math.max(buttonAreaTop + BUTTON_HEIGHT * 2 + BUTTON_GAP, hintY - 12);
        int groupHeight = BUTTON_HEIGHT * 2 + BUTTON_GAP;
        int topY = buttonAreaTop + Math.max(0, (buttonAreaBottom - buttonAreaTop - groupHeight) / 2);
        int bottomY = topY + BUTTON_HEIGHT + BUTTON_GAP;
        return new Layout(bx, topY, bottomY, hintY);
    }

    @Override
    public void render(ResearchPageRenderers.Context context, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        var bounds = context.bounds();
        Component topLabel = Component.translatable(guidesMode
                ? "thaumacontinuum.tutorial.choice.show_guides" : "thaumacontinuum.tutorial.choice.show_tutorials");
        Component bottomLabel = Component.translatable(guidesMode
                ? "thaumacontinuum.tutorial.choice.hide_guides" : "thaumacontinuum.tutorial.choice.hide_tutorials");
        Component hint = Component.translatable(guidesMode
                ? "thaumacontinuum.tutorial.choice.guides_hint" : "thaumacontinuum.tutorial.choice.tutorials_hint");

        var hintLines = BookLineWrapping.split(font.getSplitter(), hint, bounds.width());
        int hintHeight = hintLines.size() * font.lineHeight;
        var l = layout(bounds, hintHeight);

        drawVanillaButton(graphics, font, l.bx(), l.topY(), BUTTON_WIDTH, BUTTON_HEIGHT, topLabel,
                inside(mouseX, mouseY, l.bx(), l.topY(), BUTTON_WIDTH, BUTTON_HEIGHT));
        drawVanillaButton(graphics, font, l.bx(), l.bottomY(), BUTTON_WIDTH, BUTTON_HEIGHT, bottomLabel,
                inside(mouseX, mouseY, l.bx(), l.bottomY(), BUTTON_WIDTH, BUTTON_HEIGHT));

        var visualHint = net.minecraft.locale.Language.getInstance().getVisualOrder(hintLines);
        for (int i = 0; i < visualHint.size(); i++) {
            var line = visualHint.get(i);
            int lx = bounds.x() + (bounds.width() - font.width(line)) / 2;
            graphics.drawString(font, line, lx, l.hintY() + i * font.lineHeight, 0x4A3A28, false);
        }
    }

    private static void drawVanillaButton(GuiGraphics g, net.minecraft.client.gui.Font font,
            int x, int y, int width, int height, Component label, boolean hovered) {
        int v = hovered ? 86 : 66;
        g.setColor(1f, 1f, 1f, 1f);
        g.blitNineSliced(WIDGETS, x, y, width, height, 20, 4, 200, 20, 0, v);
        int textColor = hovered ? 0xFFFFA0 : 0xFFFFFF;
        g.drawCenteredString(font, label, x + width / 2, y + (height - 8) / 2, textColor);
    }

    @Override
    public boolean mouseClicked(ResearchPageRenderers.Context context, double x, double y, int button) {
        if (button != 0) return false;
        var font = Minecraft.getInstance().font;
        var bounds = context.bounds();
        Component hint = Component.translatable(guidesMode
                ? "thaumacontinuum.tutorial.choice.guides_hint" : "thaumacontinuum.tutorial.choice.tutorials_hint");
        int hintHeight = BookLineWrapping.split(font.getSplitter(), hint, bounds.width()).size() * font.lineHeight;
        var l = layout(bounds, hintHeight);

        boolean topHit = inside(x, y, l.bx(), l.topY(), BUTTON_WIDTH, BUTTON_HEIGHT);
        boolean bottomHit = inside(x, y, l.bx(), l.bottomY(), BUTTON_WIDTH, BUTTON_HEIGHT);
        if (!topHit && !bottomHit) return false;

        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        var reader = context.screen();
        if (guidesMode) {
            TCConfig.setClientPreference(TCConfig.CLIENT.showGuideTutorials, topHit);
            TCConfig.saveClientPreferences();
            reader.tree().readTutorial("TUT_GUIDE_INTRO");
            reader.tree().refresh();
            reader.returnPrevious();
        } else {
            if (topHit) {
                TCConfig.setClientPreference(TCConfig.CLIENT.showTutorials, true);
                TCConfig.saveClientPreferences();
                reader.tree().readTutorial("TUT_FIRST_MEET");
                reader.tree().refresh();
                reader.follow("TUT_WELCOME");
            } else {
                TCConfig.setClientPreference(TCConfig.CLIENT.showTutorials, false);
                TCConfig.saveClientPreferences();
                reader.tree().refresh();
                reader.navigation().selectCategory("BASICS");
                reader.onClose();
            }
        }
        return true;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
