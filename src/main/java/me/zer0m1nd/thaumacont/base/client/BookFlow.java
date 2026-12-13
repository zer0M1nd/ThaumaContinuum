package me.zer0m1nd.thaumacont.base.client;

import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import me.zer0m1nd.thaumacont.base.research.ResearchPage;

/** One native-font flow, split into physical sheets only after all visible additions have been composed. */
public final class BookFlow {
    public static final String ANCHOR="thaumacontinuum:book_anchor/";
    public static final int EMPHASIS_PURPLE=0x5B1782;
    private static final int ITEM_TOP_PAD=3, ITEM_BOTTOM_PAD=4;
    public record Element(int y,int height,FormattedCharSequence line,ResearchPage widget,Set<String> anchors,int topPad,int contentHeight) {
        public Element(int y,int height,FormattedCharSequence line,ResearchPage widget,Set<String> anchors) {
            this(y,height,line,widget,anchors,0,height);
        }
    }
    public record Sheet(ResearchPage source,List<Element> elements) {}
    public record Result(List<ResearchPage> pages,Map<Integer,Sheet> sheets,Map<String,Integer> anchors) {}
    private final Font font;
    private final me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode emphasisMode;
    private final List<ResearchPage> pages=new ArrayList<>();
    private final Map<Integer,Sheet> sheets=new HashMap<>();
    private final Map<String,Integer> anchors=new HashMap<>();
    private final List<Element> elements=new ArrayList<>();
    private MutableComponent pending=Component.empty();
    private final Set<String> waitingAnchors=new LinkedHashSet<>();
    private ResearchPage owner;
    private int y;
    private BookFlow(Font font,me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode emphasisMode) {
        this.font=font;
        this.emphasisMode=emphasisMode==null?me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode.BOLD:emphasisMode;
    }
    public static Component marker(String id){return Component.literal("\u200b").withStyle(Style.EMPTY
            .withFont(ResourceLocation.parse("thaumacontinuum:book_anchor")).withInsertion(ANCHOR+id));}
    public static Result layout(Font font,List<ResearchPage> source) {
        return layout(font,source,"",me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode.BOLD);
    }
    public static Result layout(Font font,List<ResearchPage> source,String research) {
        return layout(font,source,research,me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode.BOLD);
    }
    public static Result layout(Font font,List<ResearchPage> source,String research,me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode emphasisMode) {
        var flow=new BookFlow(font,emphasisMode);
        var linkedResearch=new HashSet<String>();
        for(var page:source) {
            if(page.pageBreak())flow.finish();
            if(!page.flow()) {flow.finish();flow.anchors.put(page.id(),flow.pages.size());flow.pages.add(page);continue;}
            if(flow.owner==null)flow.owner=page;
            flow.pending.append(marker(page.id()));
            for(var part:BookAmendments.expand(page,research,linkedResearch)) {
                if(part.type()==ResearchPage.Type.TEXT||part.type()==ResearchPage.Type.TEXT_CONCEALED) {
                    flow.pending.append(marker(part.id())).append(
                            BookComponents.decode(part.component(),part.id()+"/text",AspectTextColorMode.DARK,linkedResearch));
                }else {
                    boolean item=part.type()==ResearchPage.Type.ITEM;
                    flow.flush(item);
                    int content=height(part,font.lineHeight);
                    int topPad=item?ITEM_TOP_PAD:0;
                    int bottomPad=item?ITEM_BOTTOM_PAD:0;
                    flow.add(new Element(0,content+topPad+bottomPad,null,part,Set.of(part.id()),topPad,content));
                }
            }
        }
        flow.finish();return new Result(List.copyOf(flow.pages),Map.copyOf(flow.sheets),Map.copyOf(flow.anchors));
    }
    public static int number(ResearchPage page,String field,int fallback){var p=page.properties();return p.has(field)?p.get(field).getAsInt():fallback;}
    public static float scale(ResearchPage page){var p=page.properties();return p.has("scale")?p.get("scale").getAsFloat():1;}
    private static int height(ResearchPage page,int lineHeight) {
        if(page.type()==ResearchPage.Type.DIVIDER)return lineHeight;
        int count=page.properties().has("research_links")?page.properties().getAsJsonArray("research_links").size():
                page.properties().has("items")?page.properties().getAsJsonArray("items").size():1;
        int value=page.type()==ResearchPage.Type.ITEM?Math.min(139/Math.max(1,count),number(page,"size",16)):
                Math.round(number(page,"height",64)*Math.min(scale(page),139f/number(page,"width",64)));
        return Math.max(1,value)+(gif(page)?12:0);
    }
    public static boolean gif(ResearchPage page){return page.image().map(s->s.endsWith(".gif")).orElse(false);}
    public static Component applyEmphasis(Component source,me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode mode) {
        if(mode!=me.zer0m1nd.thaumacont.base.config.TCConfig.BookEmphasisMode.COLOR)return source;
        var out=Component.empty();
        source.visit((style,text)->{
            var effective=style;
            if(effective.isBold()) {
                effective=effective.withBold(false);
                if(effective.getClickEvent()==null&&(effective.getColor()==null||effective.getColor().getValue()==0))
                    effective=effective.withColor(EMPHASIS_PURPLE);
            }
            out.append(Component.literal(text).withStyle(effective));
            return Optional.empty();
        },Style.EMPTY);
        return out;
    }
    private static Component stripOneTrailingNewline(Component source) {
        record Run(String text,Style style,boolean anchor) {}
        var runs=new ArrayList<Run>();
        source.visit((style,text)->{
            if(text.isEmpty())return Optional.empty();
            String ins=style.getInsertion();
            boolean anchor=ins!=null&&ins.startsWith(ANCHOR);
            runs.add(new Run(text,style,anchor));
            return Optional.empty();
        },Style.EMPTY);
        int target=-1;
        for(int i=runs.size()-1;i>=0;i--)if(!runs.get(i).anchor()){target=i;break;}
        if(target<0||!runs.get(target).text().endsWith("\n"))return source;
        var out=Component.empty();
        for(int i=0;i<runs.size();i++) {
            var r=runs.get(i);
            String t=i==target?r.text().substring(0,r.text().length()-1):r.text();
            if(!t.isEmpty())out.append(Component.literal(t).withStyle(r.style()));
        }
        return out;
    }
    private void flush(boolean beforeItem) {
        if(pending.getSiblings().isEmpty())return;
        Component prepared=applyEmphasis(BookTypography.normalizeForBook(pending),emphasisMode);
        if(beforeItem)prepared=stripOneTrailingNewline(prepared);
        String visibleText=prepared.getString().replace("\u200b","");
        if(visibleText.isEmpty()) {
            prepared.visit((style,text)->{
                String ins=style.getInsertion();
                if(ins!=null&&ins.startsWith(ANCHOR))waitingAnchors.add(ins.substring(ANCHOR.length()));
                return Optional.empty();
            },Style.EMPTY);
            pending=Component.empty();
            return;
        }
        var lines=net.minecraft.locale.Language.getInstance().getVisualOrder(
                BookLineWrapping.split(font.getSplitter(),prepared,139));
        boolean trailingBreak=visibleText.endsWith("\n");
        for(int i=0;i<lines.size();i++) {
            var line=lines.get(i);var ids=new LinkedHashSet<String>();
            boolean[] visible={false};
            line.accept((offset,style,code)->{var tag=style.getInsertion();if(tag!=null&&tag.startsWith(ANCHOR))ids.add(tag.substring(ANCHOR.length()));
                else visible[0]=true;return true;});
            if(!visible[0]&&!ids.isEmpty()&&i==lines.size()-1&&!trailingBreak) {waitingAnchors.addAll(ids);continue;}
            add(new Element(0,font.lineHeight,line,null,ids));
        }
        pending=Component.empty();
    }
    private void add(Element element) {
        int limit=pages.isEmpty()?166:191;
        int topPad=element.topPad();
        int height=element.height();
        if(elements.isEmpty()&&topPad>0){height-=topPad;topPad=0;}
        if(y+height>limit&&!elements.isEmpty()){
            sheet();limit=191;
            if(topPad>0){height-=topPad;topPad=0;}
        }
        height=Math.min(height,limit);
        int contentHeight=Math.min(element.contentHeight(),Math.max(1,height-topPad));
        for(String id:waitingAnchors)anchors.putIfAbsent(id,pages.size());waitingAnchors.clear();
        for(String id:element.anchors())anchors.putIfAbsent(id,pages.size());
        elements.add(new Element(y,height,element.line(),element.widget(),element.anchors(),topPad,contentHeight));y+=height;
    }
    private void sheet(){if(owner==null)return;int index=pages.size();pages.add(owner);sheets.put(index,new Sheet(owner,List.copyOf(elements)));elements.clear();y=0;}
    private void finish(){flush(false);if(owner!=null){for(String id:waitingAnchors)anchors.putIfAbsent(id,pages.size());waitingAnchors.clear();
        if(!elements.isEmpty()){sheet();}else if(!pages.contains(owner)){sheet();}owner=null;}y=0;}
}
