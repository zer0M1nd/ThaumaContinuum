package me.zer0m1nd.thaumacont.base.client.config;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import static me.zer0m1nd.thaumacont.base.client.config.SeriesConfigScreens.label;

final class ValueScreen extends Screen {
    interface Save { void write(String value) throws Exception; }

    private final Screen parent;
    private final Component help;
    private final List<String> choices;
    private final String initial, defaultValue;
    private final boolean multiline, readOnly;
    private final Predicate<String> valid;
    private final Save save;
    private String draft;
    private Component error;
    private Button apply, cycle, reset;
    private EditBox text;
    private MultiLineEditBox lines;
    private int left, span, top;

    ValueScreen(Screen parent, Component title, Component help, String initial, String defaultValue,
                List<String> choices, boolean multiline, boolean readOnly, Predicate<String> valid, Save save) {
        super(title);
        this.parent = parent;
        this.help = help;
        this.initial = this.draft = initial;
        this.defaultValue = defaultValue;
        this.choices = choices;
        this.multiline = multiline;
        this.readOnly = readOnly;
        this.valid = valid;
        this.save = save;
    }

    @Override protected void init() {
        span = Math.min(width - 24, 420);
        left = (width - span) / 2;
        top = Math.min(height / 2, 38 + Math.min(5, font.split(help, span).size()) * 10);
        apply = null;
        if (!choices.isEmpty()) {
            cycle = addRenderableWidget(Button.builder(Component.literal(draft), b -> {
                draft = choices.get((index() + 1) % choices.size());
                update();
            }).bounds(left, top, span, 20).build());
            cycle.active = !readOnly;
        } else if (multiline) {
            lines = addRenderableWidget(new MultiLineEditBox(font, left, top, span, Math.max(24, height - top - 60), Component.empty(), title));
            lines.setValue(draft);
            lines.setValueListener(this::changed);
            lines.active = !readOnly;
        } else {
            text = addRenderableWidget(new EditBox(font, left, top, span, 20, title));
            text.setMaxLength(Integer.MAX_VALUE);
            text.setValue(draft);
            text.setResponder(this::changed);
            text.setEditable(!readOnly);
        }
        int gap = 4, w = (span - 2 * gap) / 3;
        reset = addRenderableWidget(Button.builder(label("default"), b -> {
            if (text != null) text.setValue(defaultValue);
            else if (lines != null) lines.setValue(defaultValue);
            changed(defaultValue);
        }).bounds(left, height - 29, w, 20).tooltip(Tooltip.create(label("default_value", defaultValue))).build());
        addRenderableWidget(Button.builder(readOnly ? CommonComponents.GUI_BACK : CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + w + gap, height - 29, w, 20).build());
        apply = addRenderableWidget(Button.builder(label("save"), b -> {
            try { save.write(draft); onClose(); }
            catch (Exception failure) { error = ConfigPages.failure(failure); }
        }).bounds(left + 2 * (w + gap), height - 29, w, 20).build());
        update();
    }

    private int index() {
        for (int i = 0; i < choices.size(); i++) if (choices.get(i).equalsIgnoreCase(draft)) return i;
        return -1;
    }
    private void changed(String s) { draft = s; error = null; update(); }
    private void update() {
        if (cycle != null) cycle.setMessage(ConfigEntry.shown(draft));
        if (apply == null) return;
        boolean ok = valid.test(draft);
        apply.active = !readOnly && ok && !draft.equals(initial);
        reset.active = !readOnly && !draft.equals(defaultValue);
        error = readOnly ? label("read_only") : ok ? null : label("invalid");
    }

    @Override public void tick() { if (text != null) text.tick(); if (lines != null) lines.tick(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 9, 0xffffff);
        int y = 28;
        for (var line : font.split(help, span)) {
            if (y + 9 >= top) break;
            g.drawString(font, line, left, y, 0xccd6dd);
            y += 10;
        }
        if (!multiline) {
            var hint = choices.isEmpty() ? label("default_value", defaultValue)
                    : label("choices", String.join(" / ", choices.stream().map(c -> ConfigEntry.shown(c).getString()).toList()));
            int hintY = top + 27;
            for (var line : font.split(hint, span)) {
                if (hintY + 10 >= height - 46) break;
                g.drawString(font, line, left, hintY, 0xaab6bd);
                hintY += 10;
            }
        }
        if (error != null) g.drawCenteredString(font, error, width / 2, height - 43, readOnly ? 0xe6c780 : 0xff9890);
        super.render(g, mx, my, dt);
        if (my >= 24 && my < top - 3 && mx >= left && mx < left + span)
            g.renderTooltip(font, font.split(help, Math.min(span, 260)), mx, my);
    }
}
