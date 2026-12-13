package me.zer0m1nd.thaumacont.base.client;

import java.util.List;
import java.util.UUID;
import me.zer0m1nd.thaumacont.base.api.client.ResearchPresentationClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.research.*;

/** The real tree screen. Its reader factory must preserve this opening and navigation on page transitions. */
public  class ResearchBrowserScreen extends Screen {
    @FunctionalInterface public interface ReaderFactory { Screen create(ResearchBrowserScreen tree, ResearchBookNavigation navigation); }
    private final UUID opening;
    private final ResearchBookNavigation navigation;
    private final ReaderFactory reader;
    private boolean transferring, dragging, settingsOpen, ctrlHeld, windowWasActive;
    private int left, top, categoryPage;
    private ResearchBrowserLayout layout=ResearchBrowserLayout.NORMAL;
    private String tabSelection="";
    private String requested;
    private String suggestedTutorial = "";
    private String hoverTrackTutorial = "";
    private long hoverTrackStartMs = 0L;
    private boolean suggestionLocked = false;
    private static final long SUGGESTION_LOCK_MS = 2000L;
    private Runnable suggestionTooltip;
    private record SuggestedLink(String key, int x, int y, int w, int h) {
        boolean hit(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
    }
    private final java.util.List<SuggestedLink> suggestionLinks = new java.util.ArrayList<>();
    /** Bounds of the related-research panel on the right side of the tree; empty when hidden. */
    private int panelX0, panelY0, panelX1, panelY1;
    private boolean overSuggestionPanel(double x,double y) { return panelX1>panelX0 && x>=panelX0 && x<panelX1 && y>=panelY0 && y<panelY1; }
    private net.minecraft.client.gui.components.EditBox search;
    private java.util.List<ResearchBrowser.Node> candidates=java.util.List.of();
    private int selected;
    private boolean sealedSearch;
    private static final int SEARCH_WIDTH=100, SEARCH_ROW=18;
    private record PanAnimation(String category, double fromX, double fromY, double toX, double toY, int duration) {}
    private PanAnimation animation;
    private int animationTick;
    private Component popup;
    private long popupUntil;
    private long lastRefreshedRevision = -1;
    private int lastRefreshedDifficulty = Integer.MIN_VALUE;
    private String lastSearchQuery = null;
    private long lastSearchRevision = -1;
    public ResearchBrowserScreen(UUID opening, ResearchBookNavigation navigation, ReaderFactory reader) {
        super(Component.translatable("item.thaumacontinuum.thaumonomicon"));
        this.opening = java.util.Objects.requireNonNull(opening);
        this.navigation = java.util.Objects.requireNonNull(navigation);
        this.reader = java.util.Objects.requireNonNull(reader);
    }
    public void locateRecipe(String key) {
        refresh();
        if(!navigation.focusExternal(key))return;
        readTutorial(key);
        if(navigation.open(key,false)){transferring=true;minecraft.setScreen(reader.create(this,navigation));}
    }
    public UUID opening() { return opening; }
    @Override protected void init() {
        layout=ResearchBrowserLayout.of(width,height,TCConfig.SERVER.revival.bookSize.get() && TCConfig.CLIENT.maximumResearchBrowser.get());
        left=(width-layout.width())/2;top=(height-layout.height())/2;transferring=false;dragging=false;ctrlHeld=false;
        animation = null;
        windowWasActive = minecraft != null && minecraft.isWindowActive();
        navigation.viewport(layout.viewportWidth(),layout.viewportHeight());tabSelection="";refresh();
        if(searchEnabled()) {
            String previous=search==null?"":search.getValue();
            search=new net.minecraft.client.gui.components.EditBox(font,left+20,top+5,SEARCH_WIDTH-8,10,Component.translatable("thaumacontinuum.research.search"));
            search.setBordered(false);search.setTextColor(0xffffffff);search.setHint(Component.translatable("thaumacontinuum.research.search"));search.setMaxLength(80);
            search.setResponder(value->{selected=0;refreshSearch();});search.setValue(previous);addRenderableWidget(search);
        }else search=null;
    }
    /** Addons which originally provided book search can retain it independently of the core addition. */
    protected boolean searchEnabled() { return me.zer0m1nd.thaumacont.base.api.research.ResearchPresentation.searchEnabled(TCConfig.SERVER.revival.bookSearch.get()); }
    private boolean serverHasTutorials() {
        return ResearchCatalogs.bundled().categories().stream().anyMatch(c -> c.key().equals("TUTORIAL"));
    }
    private boolean overSettingsButton(double x,double y){return x>=left+layout.width()-66&&x<left+layout.width()-20&&y>=top+2&&y<top+16;}
    private static final int SETTINGS_WIDTH = 196, ROW_HEIGHT = 18, SETTINGS_ROWS = 5;
    private int settingsLeft() { return Math.max(4, left + layout.width() - 20 - SETTINGS_WIDTH); }
    private int settingsRow(double x, double y) {
        if (x < settingsLeft() || x >= settingsLeft()+SETTINGS_WIDTH || y < top+16) return -1;
        int row = (int)(y-top-16)/ROW_HEIGHT;
        return row < SETTINGS_ROWS ? row : -1;
    }
    private void drawSettings(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean hasTutorials = serverHasTutorials();
        boolean tutorialsShown = TCConfig.CLIENT.showTutorials.get();
        var size = Component.translatable(TCConfig.CLIENT.maximumResearchBrowser.get() && TCConfig.SERVER.revival.bookSize.get()
                ? "thaumacontinuum.research.size.maximum" : "thaumacontinuum.research.size.normal");
        var mode = TCConfig.CLIENT.legacyTextMode.get();
        var changes = Component.translatable("thaumacontinuum.book.changes."+mode.name().toLowerCase(java.util.Locale.ROOT));
        var tutState = Component.translatable(tutorialsShown ? "thaumacontinuum.book.visibility.show" : "thaumacontinuum.book.visibility.hide");
        var guideState = Component.translatable(TCConfig.CLIENT.showGuideTutorials.get() ? "thaumacontinuum.book.visibility.show" : "thaumacontinuum.book.visibility.hide");
        var emphasis = Component.translatable("thaumacontinuum.book.emphasis."+TCConfig.CLIENT.bookEmphasisMode.get().name().toLowerCase(java.util.Locale.ROOT));
        var rows = List.of(
                Component.translatable("thaumacontinuum.book.size",size),
                Component.translatable("thaumacontinuum.book.changes",changes),
                Component.translatable("thaumacontinuum.book.tutorials",tutState),
                Component.translatable("thaumacontinuum.book.guide_tutorials",guideState),
                Component.translatable("thaumacontinuum.book.emphasis",emphasis));
        boolean[] enabledRows = {
                TCConfig.SERVER.revival.bookSize.get(),
                true,
                hasTutorials,
                hasTutorials && tutorialsShown,
                true
        };
        graphics.pose().pushPose(); graphics.pose().translate(0,0,500);
        for (int i=0; i<rows.size(); i++) {
            int y=top+16+i*ROW_HEIGHT;
            boolean enabled=enabledRows[i];
            ResearchWidgets.smallButton(graphics,settingsLeft(),y,SETTINGS_WIDTH,ROW_HEIGHT,enabled && settingsRow(mouseX,mouseY)==i);
            graphics.drawString(font,rows.get(i),settingsLeft()+6,y+5,enabled?0xfff3e4bb:0xff888888,false);
        }
        graphics.pose().popPose();
    }
    private String shortSearchLabel(Component label) {
        String value=label.getString();int available=SEARCH_WIDTH-8;
        return font.width(value)<=available?value:font.plainSubstrByWidth(value,available-font.width("…"))+"…";
    }
    private boolean overSearchResults(double x,double y) {
        return search!=null && search.isFocused() && !search.getValue().isBlank()
                && x>=search.getX()-4 && x<search.getX()-4+SEARCH_WIDTH
                && y>=search.getY()+12 && y<search.getY()+12+Math.max(1,candidates.size())*SEARCH_ROW;
    }
    private void refreshSearch() {
        if(search==null||search.getValue().isBlank()){candidates=java.util.List.of();sealedSearch=false;return;}
        String query=search.getValue().strip().toLowerCase(java.util.Locale.ROOT);
        var seen=new java.util.HashSet<String>();
        candidates=navigation.searchable().stream().filter(node->ClientTextSearch.contains(Component.translatable("tc.research_name."+node.original().key()).getString(),query)||ClientTextSearch.contains(node.original().key(),query))
                .filter(node->seen.add(node.original().key()))
                .sorted(java.util.Comparator.comparing(node->Component.translatable("tc.research_name."+node.original().key()).getString())).limit(8).toList();
        sealedSearch=candidates.isEmpty() && !ClientKnowledge.displaySnapshot().map(k->k.researchMarkers().contains("ELDRITCHMINOR")).orElse(false)
                && ResearchCatalogs.bundled().all().stream().anyMatch(e->e.category().equals("ELDRITCH") &&
                    (ClientTextSearch.contains(e.key(),query)||ClientTextSearch.contains(Component.translatable("tc.research_name."+e.key()).getString(),query)));
        selected=Math.min(selected,Math.max(0,candidates.size()-1));
        if(sealedSearch) ClientResearchFeedback.sealedResearch();
    }
    private void chooseSearch(int index) {
        if(index<0||index>=candidates.size())return;var node=candidates.get(index);var entry=node.original();
        if(entry.category().equals("ELDRITCH")&&!ClientKnowledge.displaySnapshot().map(k->k.researchMarkers().contains("ELDRITCHMINOR")).orElse(false)) {
            ClientResearchFeedback.sealedResearch();return;
        }
        if(!navigation.focusExternal(entry.key()))return;search.setFocused(false);search.setValue("");
        if(node.research().mirror())return;
        readTutorial(entry.key());
        if(navigation.openSearch(entry.key())){transferring=true;minecraft.setScreen(java.util.Objects.requireNonNull(reader.create(this,navigation)));}
        else { popup=Component.translatable("thaumacontinuum.research.located",Component.translatable("tc.research_name."+entry.key()));popupUntil=System.currentTimeMillis()+2500; }
    }
    private boolean obfuscate(ResearchBrowser.Node node,ResearchBrowser.View view) {
        return switch(TCConfig.CLIENT.obfuscation()) {
            case NEVER -> false;
            case ALWAYS, DEFAULT -> true;
            case DISTANCE -> view.nodes().stream().filter(other->other.state()==ResearchBrowser.State.AVAILABLE)
                    .mapToDouble(other->Math.hypot(node.x()-other.x(),node.y()-other.y())/24d).min().orElse(Double.POSITIVE_INFINITY)>TCConfig.CLIENT.researchObfuscationDistance.get();
        };
    }
    void refresh() {
        ClientKnowledge.displaySnapshot().ifPresent(knowledge -> {
            int diff = TCConfig.SERVER.researchDifficulty.get();
            var discovered = new java.util.LinkedHashMap<String, Integer>();
            knowledge.knownAspects().forEach((aspect, amount) -> discovered.put(aspect.tag(), amount));
            navigation.refresh(knowledge, discovered, diff);
            lastRefreshedRevision = ClientKnowledge.revision();
            lastRefreshedDifficulty = diff;
        });
    }
    private ResearchPresentationClient.OverlayContext overlayContext(ResearchBrowser.View view) {
        int w = layout.viewportWidth(), h = layout.viewportHeight();
        return new ResearchPresentationClient.OverlayContext(left + 16, top + 17, w, h,
                navigation.panX() + w / 2d, navigation.panY() + h / 2d, view, this::panTo);
    }
    private void panTo(double x, double y, int ticks) {
        dragging = false;
        animation = null;
        if (ticks <= 0) { navigation.centerOn(x, y); return; }
        animation = new PanAnimation(navigation.category(), navigation.panX() + layout.viewportWidth() / 2d,
                navigation.panY() + layout.viewportHeight() / 2d, x, y, ticks);
        animationTick = 0;
    }
    private void advancePan() {
        if (animation == null) return;
        var a = animation;
        if (!a.category().equals(navigation.category())) { animation = null; return; }
        double t = (double) ++animationTick / a.duration();
        double ease = t * t * (3 - 2 * t);
        navigation.centerOn(a.fromX() + ease * (a.toX() - a.fromX()), a.fromY() + ease * (a.toY() - a.fromY()));
        if (animationTick >= a.duration()) animation = null;
    }
    @Override public void tick() {
        advancePan();
        ClientBookSession.takeResult(opening).ifPresent(result -> {
            if (result.status() == me.zer0m1nd.thaumacont.base.network.BookResultPacket.Status.NOTE_CREATED && requested != null) {
                popup = Component.translatable("tc.research.popup", Component.translatable("tc.research_name." + requested));
                popupUntil = System.currentTimeMillis() + 3000;
            }
            requested = null;
        });
        if (minecraft != null) {
            boolean active = minecraft.isWindowActive();
            if (windowWasActive && !active) ctrlHeld = false;
            windowWasActive = active;
        }
        if (!ClientBookSession.active(opening)) onClose();
        else {
            long rev = ClientKnowledge.revision();
            int diff = TCConfig.SERVER.researchDifficulty.get();
            if (rev != lastRefreshedRevision || diff != lastRefreshedDifficulty) refresh();
            String q = search == null ? "" : search.getValue();
            if (!q.equals(lastSearchQuery) || rev != lastSearchRevision) {
                lastSearchQuery = q;
                lastSearchRevision = rev;
                refreshSearch();
            }
        }
    }
    @Override public boolean isPauseScreen() { return false; }
    private boolean inViewport(double x, double y) {
        return x >= left + 16 && x < left + layout.width() - 16 && y >= top + 17 && y < top + layout.height() - 17;
    }
    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private java.util.Optional<ResearchBrowser.Node> hitNode(ResearchBrowser.View view, double mx, double my) {
        if (inViewport(mx, my)) {
            var overlays = ResearchPresentationClient.overlays(view.category().key());
            if (!overlays.isEmpty()) {
                var context = overlayContext(view);
                if (overlays.stream().anyMatch(o -> o.hit(context, mx, my))) return java.util.Optional.empty();
            }
        }
        return view.hit(mx - left - 16, my - top - 17, navigation.panX(), navigation.panY(), navigation.zoom());
    }
    private int categoryPageCount() {
        return Math.max(1, (displayCategories().size() + layout.tabsPerPage() - 1) / layout.tabsPerPage());
    }
    private record FooterMetrics(int y, int height, int prevX, int prevW, int labelX, int labelW, int nextX, int nextW, int zoomX, int zoomW, boolean showZoom, String pageText, String zoomText) {}
    private FooterMetrics footerMetrics(int totalPages) {
        String pageText = (categoryPage + 1) + "/" + totalPages;
        String zoomText = navigation.zoomPercent() + "%";
        int height = 14, y = top + layout.height() - 15;
        int btnW = 16, gap = 2;
        int labelW = Math.max(24, font.width(pageText) + 8);
        int pagerW = btnW + gap + labelW + gap + btnW;
        int prevX = left + (layout.width() - pagerW) / 2;
        int labelX = prevX + btnW + gap;
        int nextX = labelX + labelW + gap;
        int zoomW = Math.max(34, font.width(zoomText) + 8);
        int zoomX = left + layout.width() - 20 - zoomW;
        boolean showZoom = zoomX >= nextX + btnW + 4;
        return new FooterMetrics(y, height, prevX, btnW, labelX, labelW, nextX, btnW, zoomX, zoomW, showZoom, pageText, zoomText);
    }
    private void drawFooter(GuiGraphics graphics, int mouseX, int mouseY, int totalPages, FooterMetrics f) {
        boolean prevEnabled = categoryPage > 0, nextEnabled = categoryPage < totalPages - 1;
        boolean interactive = !settingsOpen && !overSearchResults(mouseX, mouseY);
        boolean prevHover = interactive && prevEnabled && inside(mouseX, mouseY, f.prevX(), f.y(), f.prevW(), f.height());
        boolean nextHover = interactive && nextEnabled && inside(mouseX, mouseY, f.nextX(), f.y(), f.nextW(), f.height());
        ResearchWidgets.smallButton(graphics, f.prevX(), f.y(), f.prevW(), f.height(), prevHover);
        graphics.drawCenteredString(font, "<", f.prevX() + f.prevW() / 2, f.y() + 3, prevEnabled ? 0xfff3e4bb : 0xff7a7060);
        graphics.fill(f.labelX(), f.y(), f.labelX() + f.labelW(), f.y() + f.height(), 0xB0000000);
        graphics.drawCenteredString(font, f.pageText(), f.labelX() + f.labelW() / 2, f.y() + 3, 0xffeeeeee);
        ResearchWidgets.smallButton(graphics, f.nextX(), f.y(), f.nextW(), f.height(), nextHover);
        graphics.drawCenteredString(font, ">", f.nextX() + f.nextW() / 2, f.y() + 3, nextEnabled ? 0xfff3e4bb : 0xff7a7060);
        if (f.showZoom()) {
            graphics.fill(f.zoomX(), f.y(), f.zoomX() + f.zoomW(), f.y() + f.height(), 0xC0000000);
            graphics.renderOutline(f.zoomX(), f.y(), f.zoomW(), f.height(), 0xff6b5230);
            graphics.drawCenteredString(font, f.zoomText(), f.zoomX() + f.zoomW() / 2, f.y() + 3,
                    navigation.zoomPercent() == 100 ? 0xffeeeeee : 0xfff3d479);
        }
    }
    private void playPageSound() {
        if (minecraft != null && minecraft.player != null)
            minecraft.player.playSound(me.zer0m1nd.thaumacont.base.content.TCSounds.PAGE.get(), 1f, 1f);
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        suggestionTooltip = null;
        var categories = visibleCategories();
        int totalPages = categoryPageCount();
        var footer = footerMetrics(totalPages);
        navigation.view().ifPresent(view -> {
            ResearchBrowserArtwork.draw(graphics, view, categories, left, top, navigation.panX(), navigation.panY(),
                    (minecraft.player == null ? 0 : minecraft.player.tickCount) + partialTick, System.currentTimeMillis(), java.util.Set.of(),
                    (g, original, x, y, locked) -> ResearchDisplayItems.bundled().resolve(original, System.currentTimeMillis())
                            .ifPresent(stack -> ResearchMirrorItems.draw(g,stack,x,y)),layout,navigation.zoom(),
                    TCConfig.SERVER.revival.bookSize.get() && TCConfig.CLIENT.maximumResearchBrowser.get());
            drawSuggestions(graphics,view,categories,mouseX,mouseY);
            var overlays = ResearchPresentationClient.overlays(view.category().key());
            if (!overlays.isEmpty()) {
                var context = overlayContext(view);
                for (int i = overlays.size() - 1; i >= 0; i--)
                    overlays.get(i).draw(graphics, context, mouseX, mouseY);
            }
            hitNode(view, mouseX, mouseY).ifPresent(node -> {
                if(!settingsOpen && !overSearchResults(mouseX,mouseY) && !overSuggestionPanel(mouseX,mouseY))hint(node).ifPresent(value -> ResearchNodeTooltip.drawAvoidPanel(graphics, font, node, value,
                        mouseX, mouseY, width, height, System.currentTimeMillis(),obfuscate(node,view),panelX0,panelX1,false));
            });
        });
        if (popup != null && System.currentTimeMillis() < popupUntil) {
            var lines = font.split(popup, 150); int centerY = top + layout.height()/2+13, half = lines.size() * font.lineHeight / 2;
            graphics.fill(left + layout.width()/2-78, centerY - half - 3, left + layout.width()/2+78, centerY + half + 3, 0xC0000000);
            for (int i = 0; i < lines.size(); i++) graphics.drawString(font, lines.get(i), left + layout.width()/2-75,
                    centerY - half + i * font.lineHeight, -7302913, false);
        }
        if(search!=null)graphics.fill(search.getX()-4,search.getY()-3,search.getX()-4+SEARCH_WIDTH,search.getY()+11,0xC0000000);
        super.render(graphics, mouseX, mouseY, partialTick);
        ResearchWidgets.smallButton(graphics,left+layout.width()-66,top+2,46,14,overSettingsButton(mouseX,mouseY));
        graphics.drawCenteredString(font,Component.translatable("thaumacontinuum.book.settings"),left+layout.width()-43,top+5,0xfff3e4bb);
        drawFooter(graphics, mouseX, mouseY, totalPages, footer);
        if (settingsOpen) {
            drawSettings(graphics,mouseX,mouseY);
            return;
        }
        if(search!=null&&search.isFocused()&&!search.getValue().isBlank()) {
            graphics.pose().pushPose();graphics.pose().translate(0,0,500);int x=search.getX()-4,y=search.getY()+12;
            if(candidates.isEmpty()){graphics.fill(x,y,x+SEARCH_WIDTH,y+SEARCH_ROW,0xC0000000);graphics.drawString(font,shortSearchLabel(Component.translatable(sealedSearch?"thaumacontinuum.research.eldritch_sealed":"thaumacontinuum.research.no_results")),x+4,y+5,0xffaaaaaa,false);}
            for(int i=0;i<candidates.size();i++) {
                boolean hover=mouseX>=x&&mouseX<x+SEARCH_WIDTH&&mouseY>=y+i*SEARCH_ROW&&mouseY<y+(i+1)*SEARCH_ROW;
                graphics.fill(x,y+i*SEARCH_ROW,x+SEARCH_WIDTH,y+(i+1)*SEARCH_ROW,hover||i==selected?0xD0403048:0xC0000000);
                graphics.drawString(font,shortSearchLabel(Component.translatable("tc.research_name."+candidates.get(i).original().key())),x+4,y+i*SEARCH_ROW+5,0xffffffff,false);
            }
            graphics.pose().popPose();
        }
        if (!overSearchResults(mouseX, mouseY)) {
            if (categoryPage > 0 && inside(mouseX, mouseY, footer.prevX(), footer.y(), footer.prevW(), footer.height()))
                graphics.renderTooltip(font, Component.translatable("thaumacontinuum.book.prev_page"), mouseX, mouseY);
            else if (categoryPage < totalPages - 1 && inside(mouseX, mouseY, footer.nextX(), footer.y(), footer.nextW(), footer.height()))
                graphics.renderTooltip(font, Component.translatable("thaumacontinuum.book.next_page"), mouseX, mouseY);
            else if (footer.showZoom() && inside(mouseX, mouseY, footer.zoomX(), footer.y(), footer.zoomW(), footer.height()))
                graphics.renderTooltip(font, Component.translatable("thaumacontinuum.book.zoom_hint"), mouseX, mouseY);
        }
        for (int index = 0; index < categories.size(); index++) {
            int tx = left + layout.tabX(index), ty = top + layout.tabY(index);
            if (mouseX >= tx && mouseX < tx + 24 && mouseY >= ty && mouseY < ty + 24) {
                var category = categories.get(index);
                var lines = new java.util.ArrayList<Component>();
                lines.add(Component.translatable("tc.research_category." + category.key())
                    .append(categories.get(index).key().equals("ELDRITCH") && minecraft.player.getAbilities().instabuild
                        && ClientKnowledge.displaySnapshot().map(k -> !k.researchMarkers().contains("ELDRITCHMINOR")).orElse(false)
                        ? Component.translatable("thaumacontinuum.research.creative_unlock") : Component.empty()));
                var progress = navigation.completion(category);
                lines.add(Component.literal(progress.label()).withStyle(progress.finished()
                        ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY));
                BookRecipeViewer.modName(category.modId()).ifPresent(lines::add);
                graphics.renderComponentTooltip(font,lines.stream().flatMap(line->ResearchNodeTooltip.textLines(line).stream()).toList(),mouseX,mouseY);
            }
        }
        if (suggestionTooltip != null && !settingsOpen && !overSearchResults(mouseX, mouseY)) {
            suggestionTooltip.run();
        }
    }
    private List<ResearchCatalog.Category> displayCategories() {
        var list=new java.util.ArrayList<>(navigation.categories());
        if(minecraft.player!=null && minecraft.player.getAbilities().instabuild && list.stream().noneMatch(c->c.key().equals("ELDRITCH")))
            ResearchCatalogs.bundled().categories().stream().filter(c->c.key().equals("ELDRITCH")).findFirst().ifPresent(list::add);
        return list;
    }
    private static java.util.List<String> relatedResearch(ResearchDefinition research) {
        return research.suggestedResearch().stream()
                .filter(key -> ResearchCatalogs.bundled().find(key)
                        .filter(ResearchCatalogs::enabled)
                        .filter(e -> !e.tutorial() || (TCConfig.CLIENT.showTutorials.get()
                                && (!e.guide() || TCConfig.CLIENT.showGuideTutorials.get())))
                        .isPresent())
                .distinct().toList();
    }
    private Component researchName(String key) {
        return Component.translatable("tc.research_name." + key);
    }
    private String fitText(String value,int available) {
        if(font.width(value)<=available)return value;
        return font.plainSubstrByWidth(value,Math.max(0,available-font.width("\u2026")))+"\u2026";
    }
    private ResearchBrowser.Node suggestionMirrorNode(String key) {
        var original = ResearchCatalogs.bundled().find(key).orElse(null);
        if (original == null) return null;
        var knowledge = ClientKnowledge.displaySnapshot().orElse(null);
        boolean done = knowledge != null && knowledge.researchMarkers().contains(original.key());
        boolean unlocked = done || (knowledge != null && new ResearchRules(ResearchCatalogs.bundled(), ResearchCatalogs::enabled)
                .prerequisites(knowledge, original.key()));
        var state = done ? ResearchBrowser.State.COMPLETE : unlocked ? ResearchBrowser.State.AVAILABLE : ResearchBrowser.State.LOCKED;
        String mirrorKey = original.key().length() > 110 ? "PANEL_MIRROR" : original.key() + "_PANEL_MIRROR";
        var mirrorDef = new ResearchDefinition(mirrorKey, navigation.category(), original.aspects(),
                List.of(), List.of(), List.of(), original.flags(), original.complexity(), original.warp(),
                original.display(), original.triggers(), List.of(), original.noteSeeds(),
                new ResearchDefinition.Reference(java.util.Optional.of(original.key()), java.util.Map.of()),
                original.noteLayout(), original.modId(), List.of());
        return new ResearchBrowser.Node(mirrorDef, 0, 0, state, unlocked, ResearchBrowser.Frame.NORMAL, false, original);
    }
    private static void drawCircularProgress(GuiGraphics g, float cx, float cy, float innerR, float outerR,
            float progress, int trackColor, int fillColor, boolean lockedGlow) {
        var matrix = g.pose().last().pose();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        if (lockedGlow) drawRingArc(matrix, cx, cy, outerR, outerR + 1.6f, 1f, 0x36FFD966);
        drawRingArc(matrix, cx, cy, innerR, outerR, 1f, trackColor);
        if (progress > 0.005f) drawRingArc(matrix, cx, cy, innerR, outerR, Math.min(1f, progress), fillColor);
    }
    private static void drawRingArc(org.joml.Matrix4f matrix, float cx, float cy, float innerR, float outerR,
            float fraction, int argb) {
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, gr = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        int steps = Math.max(8, (int) Math.ceil(56 * fraction));
        var buffer = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        buffer.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_STRIP,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            double angle = -Math.PI / 2.0 + (2.0 * Math.PI * fraction) * i / steps;
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            buffer.vertex(matrix, cx + cos * outerR, cy + sin * outerR, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, cx + cos * innerR, cy + sin * innerR, 0).color(r, gr, b, a).endVertex();
        }
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buffer.end());
    }
    private static void drawPixelPadlock(GuiGraphics g, int cx, int cy, int color, int keyhole) {
        // Compact 5x5 pixel-art padlock with clean air gap inside innerR=4.8f ring
        g.fill(cx - 1, cy - 3, cx + 2, cy - 2, color); // shackle top
        g.fill(cx - 1, cy - 2, cx, cy - 1, color);     // shackle left
        g.fill(cx + 1, cy - 2, cx + 2, cy - 1, color); // shackle right
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, color); // lock body
        g.fill(cx, cy, cx + 1, cy + 2, keyhole);       // keyhole notch
    }
    private static void drawPixelCheck(GuiGraphics g, int x, int y, int color) {
        // Crisp 5x4 pixel checkmark
        g.fill(x, y + 1, x + 1, y + 3, color);
        g.fill(x + 1, y + 2, x + 2, y + 4, color);
        g.fill(x + 2, y + 1, x + 3, y + 3, color);
        g.fill(x + 3, y, x + 4, y + 2, color);
        g.fill(x + 4, y - 1, x + 5, y + 1, color);
    }
    private static void drawPixelChevron(GuiGraphics g, int x, int y, int color) {
        // Crisp 3x5 right-pointing chevron
        g.fill(x, y, x + 1, y + 1, color);
        g.fill(x + 1, y + 1, x + 2, y + 2, color);
        g.fill(x + 2, y + 2, x + 3, y + 3, color);
        g.fill(x + 1, y + 3, x + 2, y + 4, color);
        g.fill(x, y + 4, x + 1, y + 5, color);
    }
    private static void drawArcanePanelFrame(GuiGraphics g, int x0, int y0, int x1, int y1, boolean locked) {
        // Soft layered drop shadow for clean separation over world or magenta nebula
        g.fill(x0 + 1, y0 + 2, x1 + 3, y1 + 3, 0x48000000);
        g.fill(x0 + 2, y0 + 3, x1 + 4, y1 + 4, 0x28000000);
        // Deep obsidian outer shell
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xEC0A0710);
        // Dark arcane indigo gradient body
        g.fillGradient(x0, y0, x1, y1, 0xF51D172B, 0xF5120D1B);
        // Beveled aged-bronze / luminous-gold outer trim
        int lightEdge = locked ? 0xFFE8C25D : 0xFF8E703E;
        int darkEdge = locked ? 0xFF9F7829 : 0xFF4D391D;
        int innerGlow = locked ? 0x58F2CC68 : 0x2CC8A252;
        g.fill(x0, y0, x1, y0 + 1, lightEdge);
        g.fill(x0, y0, x0 + 1, y1, lightEdge);
        g.fill(x0, y1 - 1, x1, y1, darkEdge);
        g.fill(x1 - 1, y0, x1, y1, darkEdge);
        // Recessed inner hairline cleanly inset from corner brackets
        g.fill(x0 + 4, y0 + 2, x1 - 4, y0 + 3, innerGlow);
        g.fill(x0 + 4, y1 - 3, x1 - 4, y1 - 2, innerGlow);
        g.fill(x0 + 2, y0 + 4, x0 + 3, y1 - 4, innerGlow);
        g.fill(x1 - 3, y0 + 4, x1 - 2, y1 - 4, innerGlow);
        // Subtle mid-edge brass crest on top and bottom border
        int midX = (x0 + x1) / 2;
        int crest = locked ? 0xFFFFE68C : 0xFFBD9750;
        g.fill(midX - 5, y0, midX + 5, y0 + 1, crest);
        g.fill(midX - 5, y1 - 1, midX + 5, y1, crest);
        // Carved corner brass L-caps + specular rivets
        int rivet = locked ? 0xFFFFEC9E : 0xFFCBA65E;
        int cap = locked ? 0xFFC5993B : 0xFF6B5028;
        int[][] corners = {{x0, y0, 1, 1}, {x1 - 1, y0, -1, 1}, {x0, y1 - 1, 1, -1}, {x1 - 1, y1 - 1, -1, -1}};
        for (int[] c : corners) {
            int cx = c[0], cy = c[1], dx = c[2], dy = c[3];
            g.fill(Math.min(cx, cx + dx * 3), cy, Math.max(cx, cx + dx * 3) + 1, cy + 1, rivet);
            g.fill(cx, Math.min(cy, cy + dy * 3), cx + 1, Math.max(cy, cy + dy * 3) + 1, rivet);
            g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, cap);
            g.fill(cx + dx * 2, cy + dy * 2, cx + dx * 2 + 1, cy + dy * 2 + 1, rivet);
        }
    }
    /** Related research panel shown beside the book with 2-second circular hover lock. */
    private void drawSuggestions(GuiGraphics g,ResearchBrowser.View view,java.util.List<me.zer0m1nd.thaumacont.base.research.ResearchCatalog.Category> categories,int mx,int my) {
        long now = System.currentTimeMillis();
        var hoveredWithRelated = (!settingsOpen && !overSearchResults(mx, my) && !overSuggestionPanel(mx, my))
                ? hitNode(view, mx, my).filter(node -> !relatedResearch(node.original()).isEmpty())
                : java.util.Optional.<ResearchBrowser.Node>empty();
        if (!suggestionLocked) {
            if (hoveredWithRelated.isPresent()) {
                String key = hoveredWithRelated.get().original().key();
                suggestedTutorial = key;
                if (!key.equals(hoverTrackTutorial)) {
                    hoverTrackTutorial = key;
                    hoverTrackStartMs = now;
                } else if (now - hoverTrackStartMs >= SUGGESTION_LOCK_MS) {
                    suggestionLocked = true;
                }
            } else {
                hoverTrackTutorial = "";
                hoverTrackStartMs = 0L;
            }
        }
        suggestionLinks.clear();panelX0=panelY0=panelX1=panelY1=0;
        var source=view.nodes().stream().filter(node -> node.original().key().equals(suggestedTutorial)).findFirst().orElse(null);
        var keys=source==null?java.util.List.<String>of():relatedResearch(source.original());
        if(keys.isEmpty()){suggestedTutorial="";suggestionLocked=false;hoverTrackTutorial="";hoverTrackStartMs=0L;return;}
        boolean filling = !suggestionLocked && source.original().key().equals(hoverTrackTutorial) && hoverTrackStartMs > 0L;
        float lockProgress = suggestionLocked ? 1f
                : (filling ? Math.min(1f, (now - hoverTrackStartMs) / (float) SUGGESTION_LOCK_MS) : 0f);
        final int pad=6, headerIcon=16, socketSize=headerIcon+4, row=19, gap=4, ringBox=15;
        int viewTop=top+17, viewBottom=top+layout.height()-17;
        int bookRight=left+layout.width();
        int rightTabOverhang=0;
        for (int i=0;i<categories.size();i++) {
            int end=layout.tabX(i)+24;
            if (end>layout.width()) rightTabOverhang=Math.max(rightTabOverhang,end-layout.width());
        }
        int externalLeft=bookRight+(rightTabOverhang>0?rightTabOverhang+4:7);
        int externalSpace=this.width-externalLeft-4;
        boolean outside=externalSpace>=112;
        int maxWidth=outside?Math.min(168,externalSpace):Math.min(160,Math.max(116,(layout.viewportWidth())*3/5));
        int titleTextMax=Math.max(50,maxWidth-pad*2-socketSize-gap);
        var title=BookLineWrapping.split(font.getSplitter(),researchName(source.original().key()),titleTextMax).stream().limit(2).toList();
        var visualTitle=net.minecraft.locale.Language.getInstance().getVisualOrder(title);
        int titleHeight=Math.max(socketSize,visualTitle.size()*font.lineHeight+2);
        var label=Component.translatable("thaumacontinuum.research.related").getString();
        String lockText;
        if (suggestionLocked) {
            lockText = Component.translatable("thaumacontinuum.research.related_locked").getString();
        } else if (filling) {
            float rem = Math.max(0.1f, (SUGGESTION_LOCK_MS - (now - hoverTrackStartMs)) / 1000f);
            lockText = String.format(java.util.Locale.ROOT, "%.1fs", rem);
        } else {
            lockText = Component.translatable("thaumacontinuum.research.related_lock_hint").getString();
        }
        var footerText=Component.translatable(suggestionLocked?"thaumacontinuum.research.related_unlock_hint":"thaumacontinuum.research.related_hold_hint").getString();
        int subHeaderH=Math.max(font.lineHeight,ringBox);
        // Constant-height recessed footer band so locking produces zero layout jump.
        int footerH=font.lineHeight+8;
        int fixed=pad+titleHeight+7+subHeaderH+4+footerH+4;
        int availHeight=Math.max(fixed+row,(outside?this.height-14:viewBottom-viewTop-8));
        int rows=Math.max(1,Math.min(keys.size(),(availHeight-fixed)/row));
        var names=new java.util.ArrayList<String>();
        var rowNodes=new java.util.ArrayList<ResearchBrowser.Node>();
        int content=font.width(label)+gap+ringBox+4+Math.max(font.width(lockText),font.width(Component.translatable("thaumacontinuum.research.related_locked").getString()));
        content=Math.max(content,font.width(footerText)+4);
        for(var line:visualTitle)content=Math.max(content,font.width(line)+gap+socketSize);
        int baseRowBudget=maxWidth-10-22-2;
        for(int i=0;i<rows;i++) {
            var mn=suggestionMirrorNode(keys.get(i));
            rowNodes.add(mn);
            int rightReserve=(mn!=null&&mn.state()==ResearchBrowser.State.COMPLETE)?9:0;
            String name=i==rows-1&&rows<keys.size()?"\u2026":fitText(researchName(keys.get(i)).getString(),baseRowBudget-rightReserve);
            names.add(name);content=Math.max(content,font.width(name)+22+rightReserve);
        }
        int panelWidth=Math.min(maxWidth,Math.max(116,content+pad*2)), panelHeight=fixed+rows*row;
        if (outside) {
            panelX0=externalLeft;panelX1=panelX0+panelWidth;
        } else {
            panelX1=Math.min(this.width-6,left+layout.width()-20);panelX0=panelX1-panelWidth;
        }
        panelY0=Math.max(Math.max(6,top+16),Math.min(this.height-panelHeight-6,(viewTop+viewBottom)/2-panelHeight/2));
        panelY1=panelY0+panelHeight;
        g.pose().pushPose();g.pose().translate(0,0,220);
        drawArcanePanelFrame(g,panelX0,panelY0,panelX1,panelY1,suggestionLocked);
        // Header dark-velvet band
        int headerBottom=panelY0+pad+titleHeight+3;
        g.fillGradient(panelX0+3,panelY0+3,panelX1-3,headerBottom,0x5A352552,0x281D152C);
        int y=panelY0+pad;
        // Inset icon socket aligned to unified left spine (panelX0+pad)
        int sockX=panelX0+pad, sockY=y+(titleHeight-socketSize)/2;
        g.fill(sockX,sockY,sockX+socketSize,sockY+socketSize,0x98090610);
        g.renderOutline(sockX,sockY,socketSize,socketSize,suggestionLocked?0x99E5BF5E:0x6684683B);
        int sockDot=suggestionLocked?0xFFFFE999:0xFFB8924C;
        g.fill(sockX,sockY,sockX+1,sockY+1,sockDot);
        g.fill(sockX+socketSize-1,sockY,sockX+socketSize,sockY+1,sockDot);
        g.fill(sockX,sockY+socketSize-1,sockX+1,sockY+socketSize,sockDot);
        g.fill(sockX+socketSize-1,sockY+socketSize-1,sockX+socketSize,sockY+socketSize,sockDot);
        ResearchLinkIcons.draw(g,source.original().key(),sockX+2,sockY+2,headerIcon,1f);
        int titleX=sockX+socketSize+gap;
        int titleY=y+(titleHeight-visualTitle.size()*font.lineHeight)/2+1;
        for(int i=0;i<visualTitle.size();i++)
            g.drawString(font,visualTitle.get(i),titleX,titleY+i*font.lineHeight,0xFFF6E7C1,true);
        y=headerBottom;
        // Ornamental header divider with centered 5x3 diamond pip
        int divCol=suggestionLocked?0x8CE8C25D:0x58B89040;
        int gemCol=suggestionLocked?0xFFFFE485:0xFFC49D52;
        g.fill(panelX0+pad,y,panelX1-pad,y+1,divCol);
        int midX=(panelX0+panelX1)/2;
        g.fill(midX-2,y,midX+3,y+1,gemCol);
        g.fill(midX-1,y-1,midX+2,y+2,gemCol);
        y+=4;
        // Subheader row: label aligned to left spine, live countdown / locked status + circular progress ring on right
        g.drawString(font,label,panelX0+pad,y+(subHeaderH-font.lineHeight)/2+1,0xFFD9B25E,false);
        float ringCx=panelX1-pad-7.0f, ringCy=y+subHeaderH/2f;
        drawCircularProgress(g,ringCx,ringCy,4.8f,6.3f,lockProgress,0x664A3D58,suggestionLocked?0xFFFFDF73:0xFFE8B84E,suggestionLocked);
        if (suggestionLocked) {
            drawPixelPadlock(g,(int)Math.round(ringCx),(int)Math.round(ringCy),0xFFFFDF73,0xFF1A1424);
        } else if (lockProgress > 0.01f) {
            int nx=(int)Math.round(ringCx), ny=(int)Math.round(ringCy-5.5f);
            g.fill(nx,ny,nx+1,ny+2,0xFFFFF2B8);
        }
        int statusW=font.width(lockText);
        if (panelX0+pad+font.width(label)+4 < (int)ringCx-8-statusW) {
            int statusCol=suggestionLocked?0xFFFFDF73:(filling?0xFFECC96B:0xFFA396B2);
            g.drawString(font,lockText,(int)ringCx-9-statusW,y+(subHeaderH-font.lineHeight)/2+1,statusCol,false);
        }
        y+=subHeaderH+3;
        // Research list rows
        for(int i=0;i<rows;i++,y+=row) {
            boolean more=i==rows-1&&rows<keys.size();
            var link=new SuggestedLink(keys.get(i),panelX0+5,y,panelWidth-10,row-1);
            boolean hover=!more&&!settingsOpen&&!overSearchResults(mx,my)&&link.hit(mx,my);
            if (hover) {
                g.fillGradient(link.x(),link.y(),link.x()+link.w(),link.y()+link.h(),0x68BE913B,0x427A5522);
                g.fill(link.x(),link.y(),link.x()+2,link.y()+link.h(),0xFFFFE27A);
                g.renderOutline(link.x(),link.y(),link.w(),link.h(),0xAAE8C46E);
            } else {
                g.fill(link.x(),link.y(),link.x()+link.w(),link.y()+link.h(),i%2==0?0x3C281F3A:0x24191328);
                g.fill(link.x(),link.y()+link.h()-1,link.x()+link.w(),link.y()+link.h(),0x229C7E46);
            }
            String name=names.get(i);
            if(!more) {
                var mn=rowNodes.get(i);
                var st=mn==null?ResearchBrowser.State.LOCKED:mn.state();
                // State-tinted 16x16 icon well pixel-aligned to header icon (panelX0+8), clear of 2px hover accent bar
                int wellX=link.x()+3, wellY=link.y()+1;
                g.fill(wellX,wellY,wellX+16,wellY+16,0x640A0710);
                int wellOutline=hover?0x99F2CE6E
                        :(st==ResearchBrowser.State.COMPLETE?0x779CD878
                        :(st==ResearchBrowser.State.AVAILABLE?0x55B89A58:0x3672628C));
                g.renderOutline(wellX-1,wellY-1,18,18,wellOutline);
                ResearchLinkIcons.draw(g,keys.get(i),wellX,wellY,16,1f);
                suggestionLinks.add(link);
                int textColor = hover ? 0xFFFFF5BC
                        : (st == ResearchBrowser.State.COMPLETE ? 0xFFF5E9C8
                        : (st == ResearchBrowser.State.AVAILABLE ? 0xFFE8E1F2 : 0xFFA69BB8));
                g.drawString(font,name,link.x()+22,link.y()+4,textColor,false);
                if (hover && 22 + font.width(name) + 7 <= link.w()) {
                    drawPixelChevron(g,link.x()+link.w()-6,link.y()+6,0xFFFFE27A);
                } else if (st == ResearchBrowser.State.COMPLETE) {
                    drawPixelCheck(g,link.x()+link.w()-8,link.y()+7,0xFF8CE070);
                }
            } else {
                g.drawString(font,name,link.x()+6,link.y()+4,0xFFA89EB4,false);
            }
        }
        // Recessed constant-height footer band mirroring header velvet band
        int footerTop=y+2;
        g.fillGradient(panelX0+3,footerTop,panelX1-3,panelY1-3,
                suggestionLocked?0x48382914:0x360C0914,suggestionLocked?0x3022180C:0x48090710);
        g.fill(panelX0+pad,footerTop,panelX1-pad,footerTop+1,suggestionLocked?0x66E5BF5E:0x2C9C824C);
        g.drawCenteredString(font,footerText,(panelX0+panelX1)/2,footerTop+4,suggestionLocked?0xFFE4CA86:0xFF887C99);
        g.pose().popPose();
        for(var link:suggestionLinks)if(link.hit(mx,my)) {
            var mirrorNode = suggestionMirrorNode(link.key());
            if (mirrorNode != null) {
                hint(mirrorNode).ifPresent(value -> suggestionTooltip = () -> ResearchNodeTooltip.drawAvoidPanel(
                        g, font, mirrorNode, value, mx, my, this.width, this.height, now, false, panelX0, panelX1, true));
            }
            break;
        }
    }
    private java.util.List<me.zer0m1nd.thaumacont.base.research.ResearchCatalog.Category> visibleCategories() {
        var all=displayCategories();
        if(!navigation.category().equals(tabSelection)) {
            for(int index=0;index<all.size();index++)if(all.get(index).key().equals(navigation.category()))categoryPage=index/layout.tabsPerPage();
            tabSelection=navigation.category();
        }
        categoryPage=Math.max(0,Math.min(categoryPage,Math.max(0,(all.size()-1)/layout.tabsPerPage())));
        return all.subList(categoryPage*layout.tabsPerPage(),Math.min(all.size(),categoryPage*layout.tabsPerPage()+layout.tabsPerPage()));
    }
    private static boolean isControlKey(int key) {
        return key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL
                || net.minecraft.client.Minecraft.ON_OSX && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SUPER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SUPER);
    }
    private boolean controlHeld() { return hasControlDown() || ctrlHeld; }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
        if (delta != 0 && controlHeld() && !settingsOpen && !overSearchResults(x, y)) {
            double anchorX = inViewport(x, y) ? x - left - 16 : layout.viewportWidth() / 2.0;
            double anchorY = inViewport(x, y) ? y - top - 17 : layout.viewportHeight() / 2.0;
            navigation.stepZoom(delta > 0 ? 1 : -1, anchorX, anchorY);
            return true;
        }
        return super.mouseScrolled(x,y,delta);
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!ClientBookSession.active(opening)) return false;
        if (button==0 && overSettingsButton(x,y)) {
            settingsOpen=!settingsOpen; dragging=false;
            if (search!=null) search.setFocused(false);
            return true;
        }
        if (settingsOpen) {
            int row=settingsRow(x,y);
            if (button==0 && row==0 && TCConfig.SERVER.revival.bookSize.get()) {
                var size = TCConfig.CLIENT.maximumResearchBrowser;
                TCConfig.setClientPreference(size, !size.get());
                TCConfig.saveClientPreferences();
                rebuildWidgets();
            } else if (button==0 && row==1) {
                var modes=TCConfig.LegacyTextMode.values();
                var mode=TCConfig.CLIENT.legacyTextMode;
                TCConfig.setClientPreference(mode, modes[(mode.get().ordinal() + 1) % modes.length]);
                TCConfig.saveClientPreferences();
            } else if (button==0 && row==2 && serverHasTutorials()) {
                var opt = TCConfig.CLIENT.showTutorials;
                TCConfig.setClientPreference(opt, !opt.get());
                TCConfig.saveClientPreferences();
                suggestedTutorial="";suggestionLocked=false;hoverTrackTutorial="";hoverTrackStartMs=0L;
                refresh();refreshSearch();
            } else if (button==0 && row==3 && serverHasTutorials() && TCConfig.CLIENT.showTutorials.get()) {
                var opt = TCConfig.CLIENT.showGuideTutorials;
                TCConfig.setClientPreference(opt, !opt.get());
                TCConfig.saveClientPreferences();
                refresh();refreshSearch();
            } else if (button==0 && row==4) {
                var modes=TCConfig.BookEmphasisMode.values();
                var mode=TCConfig.CLIENT.bookEmphasisMode;
                TCConfig.setClientPreference(mode, modes[(mode.get().ordinal() + 1) % modes.length]);
                TCConfig.saveClientPreferences();
            } else if (row<0) settingsOpen=false;
            return true;
        }
        if (button == 2 && controlHeld()) {
            dragging = false;
            navigation.resetZoom();
            return true;
        }
        if (inViewport(x,y) && !overSearchResults(x,y)) {
            var overlays = ResearchPresentationClient.overlays(navigation.category());
            if (!overlays.isEmpty()) {
                var context = navigation.view().map(this::overlayContext);
                if (context.isPresent()) for (var overlay : overlays)
                    if (overlay.click(context.get(), x, y, button)) { dragging = false; return true; }
            }
            if (animation != null) return true;
        }
        if(overSuggestionPanel(x,y)) {
            dragging=false;
            if(button==0) {
                boolean jumped = false;
                for(var link:suggestionLinks)if(link.hit(x,y)) {
                    if (!navigation.focusExternal(link.key())) ClientResearchFeedback.sealedResearch();
                    jumped = true;
                    break;
                }
                suggestionLocked=false;hoverTrackTutorial="";hoverTrackStartMs=0L;
                if (jumped) { suggestedTutorial="";panelX0=panelY0=panelX1=panelY1=0; }
            }
            return true;
        }
        // Left-click anywhere unlocks and dismisses the related-research panel.
        if (button == 0) {
            suggestionLocked=false;hoverTrackTutorial="";hoverTrackStartMs=0L;
            suggestedTutorial="";panelX0=panelY0=panelX1=panelY1=0;
        }
        var categories = visibleCategories();
        int totalPages = categoryPageCount();
        var footer = footerMetrics(totalPages);
        if (button == 0 && !overSearchResults(x, y)) {
            if (inside(x, y, footer.prevX(), footer.y(), footer.prevW(), footer.height())) {
                dragging = false;
                if (categoryPage > 0) { categoryPage--; playPageSound(); }
                return true;
            }
            if (inside(x, y, footer.nextX(), footer.y(), footer.nextW(), footer.height())) {
                dragging = false;
                if (categoryPage < totalPages - 1) { categoryPage++; playPageSound(); }
                return true;
            }
        }
        if(queryJei(x,y,com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(button)))return true;
        if(search!=null) {
            if(overSearchResults(x,y)) {dragging=false;chooseSearch((int)(y-search.getY()-12)/SEARCH_ROW);return true;}
            if(super.mouseClicked(x,y,button)) {dragging=false;return true;}
            search.setFocused(false);
        }
        dragging = button == 0 && inViewport(x, y);
        var hit = navigation.view().flatMap(v -> hitNode(v, x, y));
        if (hit.isPresent()) {
            var node = hit.orElseThrow();
            if(node.research().mirror()) {
                if(button==0) {
                    dragging=false;
                    if(navigation.canLocate(node.original().key()))navigation.focusExternal(node.original().key());
                    else ClientResearchFeedback.sealedResearch();
                }
                return true;
            }
            if (button == 0 && guidance(node.original())) return true;
            if(button==2 && node.state()!=ResearchBrowser.State.COMPLETE && ClientBookSession.creative(opening,node.research().key()))return true;
            if(button!=0)return true;
            if (node.original().tutorial()) readTutorial(node.research().key());
            if ((node.original().tutorial() || node.state() == ResearchBrowser.State.COMPLETE) && navigation.open(node.research().key(), false)) {
                var next = java.util.Objects.requireNonNull(reader.create(this, navigation));
                transferring = true; minecraft.setScreen(next);
            } else if (node.state() == ResearchBrowser.State.AVAILABLE && hint(node).map(ResearchBookHint::requestable).orElse(false)
                    && ClientBookSession.request(opening, node.research().key())) {
                requested = node.research().key(); popupUntil = 0;
            }
            return true;
        }
        for (int index = 0; index < categories.size(); index++) {
            int tx = left + layout.tabX(index), ty = top + layout.tabY(index);
            if (x >= tx && x < tx + 24 && y >= ty && y < ty + 24) {
                var key=categories.get(index).key();
                if(button==2 && key.equals("ELDRITCH") && minecraft.player.getAbilities().instabuild)
                    ClientBookSession.creative(opening,"ELDRITCHMINOR");
                else if(button==0)navigation.selectCategory(key);
                return true;
            }
        }
        dragging = button == 0 && inViewport(x, y);
        return dragging || super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (animation != null && button == 0) return true;
        if (dragging && button == 0) { navigation.drag(dx, dy); return true; }
        return super.mouseDragged(x, y, button, dx, dy);
    }
    public boolean requestFromLink(String key) {
        var node=navigation.searchable().stream().filter(n->n.research().key().equals(key)).findFirst();
        if(node.isEmpty()||node.get().state()!=ResearchBrowser.State.AVAILABLE||!hint(node.get()).map(ResearchBookHint::requestable).orElse(false))return false;
        if(!ClientBookSession.request(opening,key))return false;
        requested=key;popupUntil=0;return true;
    }
    /** Opening a locked tutorial is read-only; eligible clicks use the authenticated server intent. */
    public void readTutorial(String key) {
        if (ResearchCatalogs.bundled().find(key).map(ResearchDefinition::tutorial).orElse(false)) requestFromLink(key);
    }
    /** Shared by tree nodes and research links in the reader. */
    boolean guidance(ResearchDefinition research) {
        if (!ClientBookSession.active(opening)) return false;
        var guidance = ClientResearchGuidance.view(research);
        if (guidance.lines().isEmpty()) return false;
        dragging = false;
        if (guidance.current() != null) {
            var condition = guidance.current().requirement();
            if (condition.kind() == ResearchRequirements.Kind.RESEARCH
                    && !navigation.focusExternal(ResearchRequirements.canonical(condition.key())))
                ClientResearchFeedback.sealedResearch();
        } else ClientBookSession.listen(opening, research.key());
        return true;
    }
    java.util.Optional<ResearchBookHint> hint(ResearchBrowser.Node node) {
        return hintFor(node);
    }
    public static java.util.Optional<ResearchBookHint> hintFor(ResearchBrowser.Node node) {
        var minecraft=net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null) return java.util.Optional.empty();
        boolean paper = false, ink = false, existing = false;
        var inv = minecraft.player.getInventory();
        for (int pass = 0; pass < 2; pass++) {
            var list = pass == 0 ? inv.items : inv.offhand;
            for (int i = 0, len = list.size(); i < len; i++) {
                var stack = list.get(i);
                if (stack.isEmpty()) continue;
                if (!paper) paper = stack.is(net.minecraft.world.item.Items.PAPER);
                if (!ink) ink = me.zer0m1nd.thaumacont.base.content.ScribingToolsItem.ink(stack) > 0;
                if (!existing && stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.ResearchNotesItem)
                    existing = ResearchNoteNbt.read(stack.getTag(), me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog()).note()
                            .filter(note -> note.key().equals(node.research().key())).isPresent();
                if (paper && ink && existing) break;
            }
            if (paper && ink && existing) break;
        }
        final boolean hasPaper = paper, hasInk = ink, hasNote = existing;
        return ClientKnowledge.displaySnapshot().map(knowledge -> ResearchBookHint.describe(node, TCConfig.SERVER.researchDifficulty.get(),
                knowledge, me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog(), hasPaper, hasInk, hasNote));
    }
    @Override public boolean mouseReleased(double x, double y, int button) { dragging = false; return super.mouseReleased(x, y, button); }
    private boolean queryJei(double x,double y,com.mojang.blaze3d.platform.InputConstants.Key key) {
        if(search!=null&&search.isFocused())return false;
        if(overSuggestionPanel(x,y))return false;
        var node=navigation.view().flatMap(v->hitNode(v,x,y));
        if(node.isEmpty())return false;
        transferring=true;
        if(BookRecipeViewer.show(node.get().original().key(),net.minecraft.world.item.ItemStack.EMPTY,key))return true;
        transferring=false;return false;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (isControlKey(key)) ctrlHeld = true;
        if (settingsOpen && key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { settingsOpen=false; return true; }
        double x=minecraft.mouseHandler.xpos()*width/minecraft.getWindow().getScreenWidth();
        double y=minecraft.mouseHandler.ypos()*height/minecraft.getWindow().getScreenHeight();
        if(queryJei(x,y,com.mojang.blaze3d.platform.InputConstants.getKey(key,scan)))return true;
        if(search!=null&&search.isFocused()) {
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER||key==org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER){chooseSearch(selected);return true;}
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN){selected=Math.min(candidates.size()-1,selected+1);return true;}
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_UP){selected=Math.max(0,selected-1);return true;}
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){search.setFocused(false);return true;}
            return search.keyPressed(key,scan,modifiers);
        }
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if (isControlKey(key)) ctrlHeld = false;
        return super.keyReleased(key, scan, modifiers);
    }
    @Override public void onClose() { ctrlHeld = false; ClientBookSession.close(opening); super.onClose(); }
    @Override public void removed() {
        me.zer0m1nd.thaumacont.base.client.background.ResearchBackgroundTextures.idle();
        ctrlHeld = false; ClientBookSession.remember(navigation); if (!transferring) ClientBookSession.close(opening);
    }
}
