package me.zer0m1nd.thaumacont.base.client.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import static me.zer0m1nd.thaumacont.base.client.config.SeriesConfigScreens.label;

final class ConfigListScreen extends Screen {
    record Row(Component title, Component detail, Runnable open) {}
    interface Rows { List<Row> get(ConfigListScreen screen) throws Exception; }

    private final Screen parent;
    private final Component subtitle;
    private final Rows source;
    private List<Row> rows = List.of();
    private final List<Button> buttons = new ArrayList<>();
    private EditBox search;
    private Button previous, next;
    private int page, pages;
    private String query = "";
    private Component error;

    ConfigListScreen(Screen parent, Component title, Component subtitle, Rows source) {
        super(title);
        this.parent = parent;
        this.subtitle = subtitle;
        this.source = source;
    }

    void open(Supplier<Screen> screen) { minecraft.setScreen(screen.get()); }

    @Override protected void init() {
        try { rows = source.get(this); error = null; }
        catch (Exception e) { rows = List.of(); error = ConfigPages.failure(e); }
        int w = Math.min(width - 24, 420);
        int x = (width - w) / 2;
        buttons.clear();
        search = addRenderableWidget(new EditBox(font, x, 40, w, 18, label("search")));
        search.setHint(label("search"));
        search.setValue(query);
        search.visible = !rows.isEmpty();
        int count = Math.max(1, (height - 105) / 24);
        for (int i = 0; i < count; i++) {
            int index = i;
            buttons.add(addRenderableWidget(Button.builder(Component.empty(), b -> filtered().get(page * buttons.size() + index).open().run())
                    .bounds(x, 64 + i * 24, w, 20).build()));
        }
        previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> changePage(-1))
                .bounds(x, height - 29, 32, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> changePage(1))
                .bounds(x + w - 32, height - 29, 32, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
                .bounds(width / 2 - 44, height - 29, 88, 20).build());
        search.setResponder(s -> { query = s; page = 0; refresh(); });
        refresh();
    }

    private List<Row> filtered() {
        if (query.isBlank()) return rows;
        String needle = query.strip().toLowerCase(Locale.ROOT);
        return rows.stream().filter(row -> (row.title().getString() + " " + row.detail().getString())
                .toLowerCase(Locale.ROOT).contains(needle)).toList();
    }

    private void refresh() {
        var found = filtered();
        pages = Math.max(1, (found.size() + buttons.size() - 1) / buttons.size());
        page = Math.max(0, Math.min(page, pages - 1));
        previous.active = page > 0;
        next.active = page + 1 < pages;
        previous.visible = next.visible = pages > 1;
        for (int i = 0; i < buttons.size(); i++) {
            var b = buttons.get(i);
            int index = page * buttons.size() + i;
            b.visible = index < found.size();
            if (b.visible) {
                var row = found.get(index);
                b.setMessage(row.title());
                b.setTooltip(Tooltip.create(row.detail()));
            }
        }
    }

    private void changePage(int offset) { page += offset; refresh(); }
    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (pages > 1 && delta != 0) { changePage(delta < 0 ? 1 : -1); return true; }
        return super.mouseScrolled(x, y, delta);
    }
    @Override public void tick() { search.tick(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 8, 0xffffff);
        if (!rows.isEmpty()) g.drawCenteredString(font, subtitle, width / 2, 24, 0xb8c5cf);
        if (error != null || !buttons.get(0).visible) {
            var message = error != null ? error : label(rows.isEmpty() ? "empty" : "no_matches");
            int y = rows.isEmpty() ? height / 2 - 12 : 72;
            for (var line : font.split(message, Math.min(420, width - 28))) {
                g.drawCenteredString(font, line, width / 2, y, error == null ? 0xcdd5da : 0xff9890);
                y += 10;
            }
        }
        if (pages > 1) g.drawString(font, (page + 1) + "/" + pages, previous.getX() + 37, height - 23, 0xffffff);
        super.render(g, mx, my, dt);
    }
}
