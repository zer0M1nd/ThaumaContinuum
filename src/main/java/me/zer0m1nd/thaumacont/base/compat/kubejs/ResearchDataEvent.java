package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.*;
import dev.latvian.mods.kubejs.event.*;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import dev.latvian.mods.kubejs.script.data.VirtualKubeJSDataPack;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import dev.latvian.mods.rhino.Context;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import me.zer0m1nd.thaumacont.base.research.ResearchPage;

/** Research authoring writes the same catalog, page, amendment and binding files as ordinary packs. */
public class ResearchDataEvent extends EventJS {
    private static EventHandler handler;
    private final Map<String,Category> categories=new LinkedHashMap<>();
    private final Map<String,Entry> entries=new LinkedHashMap<>();
    private final JsonArray patches=new JsonArray(), changes=new JsonArray(), displays=new JsonArray();
    private final JsonObject bindings=new JsonObject();
    private final Map<String,String> scriptLines=new LinkedHashMap<>();

    public static void register(EventGroup group){handler=group.server("research",()->ResearchDataEvent.class);}
    public static void generate(DataPackEventJS pack){
        if(!handler.hasListeners())return;
        var event=new ResearchDataEvent();
        int errorsBefore=ConsoleJS.SERVER.errors.size();
        handler.post(event);
        try {
            if(ConsoleJS.SERVER.errors.size()!=errorsBefore)throw new IllegalArgumentException("Research callback failed; see the preceding script error");
            var files=event.documents();
            if(files.isEmpty())return;
            // KubeJS 6.5 exposes addJson but no public getter for this reload's resource manager.
            var field=DataPackEventJS.class.getDeclaredField("wrappedManager");
            field.setAccessible(true);
            var sources=new ArrayList<PackResources>(((MultiPackResourceManager)field.get(pack)).listPacks().toList());
            var preview=new VirtualKubeJSDataPack(true);
            files.forEach((id,json)->preview.addData(id,json.toString()));
            sources.add(preview);
            // The active reload owns these packs. This temporary view must not close them.
            me.zer0m1nd.thaumacont.base.research.ResearchDefinitions.validatePack(new MultiPackResourceManager(PackType.SERVER_DATA,sources));
            files.forEach(pack::addJson);
        } catch (ReflectiveOperationException | RuntimeException error) {
            String message="Invalid Thauma Continuum research in "+event.scriptLines+": "+error.getMessage();
            ConsoleJS.SERVER.error(message,error);
            // Fail the native atomic reload. Dropping only the script rows would erase the previous valid script book.
            var failure=new JsonObject();failure.addProperty("script_error",message);
            pack.addJson(ResourceLocation.parse("kubejs:research_catalog/thaumacontinuum_scripts.json"),failure);
        }
    }

    private static String key(String value) {
        if(value==null || value.length()>128 || value.contains("..") || !value.matches("[A-Za-z0-9_:./-]+"))
            throw new IllegalArgumentException("Invalid research key: "+value);
        return value;
    }
    private static JsonArray strings(String... names){var result=new JsonArray();for(String name:names)result.add(key(name));return result;}
    private static JsonObject file(String field,JsonArray values){var root=new JsonObject();root.addProperty("format",1);root.add(field,values);return root;}
    private static void output(Map<ResourceLocation,JsonObject> files,String dir,String field,JsonArray values){
        if(!values.isEmpty())files.put(ResourceLocation.parse("kubejs:"+dir+"/thaumacontinuum_scripts.json"),file(field,values));
    }
    private void record(String name){
        var context=ScriptManager.getCurrentContext();
        if(context==null)return;
        var line=new int[1];String path=Context.getSourcePositionFromStack(context,line);
        if(path!=null)scriptLines.put(name,path+"#"+line[0]);
    }

    public Category category(String name){
        record(name);var category=categories.computeIfAbsent(key(name),Category::new);category.extendsExisting=false;return category;
    }
    public Entry research(String name,String category){
        record(name);if(entries.containsKey(key(name)))throw new IllegalArgumentException("Duplicate script research "+name);
        var group=categories.computeIfAbsent(key(category),Category::new);
        var entry=new Entry(name,group);entries.put(name,entry);group.entries.add(entry);return entry;
    }
    public void modify(String name,Consumer<Fields> edit){
        record(name);var patch=new JsonObject();patch.addProperty("research",key(name));var fields=new Fields();edit.accept(fields);
        patch.add("set",fields.row);if(!fields.addedParents.isEmpty())patch.add("addParents",fields.addedParents);patches.add(patch);
    }
    public void hide(String name){record(name);var patch=new JsonObject();patch.addProperty("research",key(name));patch.addProperty("hide",true);patches.add(patch);}
    public void note(String name,JsonObject translations){
        record(name);if(!translations.has("en_us"))throw new IllegalArgumentException("Research note needs en_us fallback");
        var row=new JsonObject();row.addProperty("research",key(name));row.addProperty("id","kubejs:"+name+"/note_"+changes.size());
        row.addProperty("kind","integration");row.addProperty("provider","kubejs");
        var provider=new JsonObject();var labels=new JsonObject();labels.addProperty("en_us","Modpack");labels.addProperty("zh_cn","整合包");provider.add("localized",labels);
        row.add("provider_name",provider);var localized=new JsonObject();localized.add("localized",translations.deepCopy());row.add("text",localized);changes.add(row);
    }
    /** Rebind an existing display alias to current RecipeManager IDs. Pass no IDs to hide its results. */
    public void bind(String displayKey,String... recipes){
        var ids=new JsonArray();for(var recipe:recipes)ids.add(AspectsEvent.id(recipe));bindings.add(key(displayKey),ids);
    }
    public void pageRecipe(JsonObject definition){
        var one=new JsonArray();one.add(definition);me.zer0m1nd.thaumacont.base.research.ResearchPageRecipes.decode(one);displays.add(definition.deepCopy());
    }
    private Map<ResourceLocation,JsonObject> documents(){
        var pack=new LinkedHashMap<ResourceLocation,JsonObject>();
        var catalog=new JsonArray();var pages=new JsonArray();
        for(var category:categories.values()){
            var row=new JsonObject();row.addProperty("key",category.name);
            if(category.extendsExisting)row.addProperty("extend",true);
            else{row.addProperty("icon",category.icon);row.addProperty("background",category.background);}
            var research=new JsonArray();
            for(var entry:category.entries){
                entry.row.addProperty("pageCount",entry.pages.rows.size());
                if(!entry.addedParents.isEmpty()){
                    var parents=entry.row.has("parents")?entry.row.getAsJsonArray("parents"):new JsonArray();
                    for(var parent:entry.addedParents)if(!parents.contains(parent))parents.add(parent);entry.row.add("parents",parents);
                }
                research.add(entry.row);var list=new JsonObject();list.addProperty("key",entry.name);list.add("pages",entry.pages.rows);pages.add(list);
            }
            row.add("research",research);catalog.add(row);
        }
        output(pack,"research_catalog","categories",catalog);output(pack,"research_pages","entries",pages);
        output(pack,"research_patches","entries",patches);output(pack,"research_changes","entries",changes);
        output(pack,"research_page_recipes","entries",displays);
        if(bindings.size()!=0)pack.put(ResourceLocation.parse("kubejs:research_recipe_bindings/thaumacontinuum_scripts.json"),bindings);
        return pack;
    }

    public static class Category {
        private final String name;
        private final List<Entry> entries=new ArrayList<>();
        private String icon="minecraft:book",background="thaumacontinuum:textures/gui/gui_researchback.png";
        private boolean extendsExisting=true;
        Category(String name){this.name=name;}
        public Category icon(String itemOrTexture){icon=AspectsEvent.id(itemOrTexture);return this;}
        public Category background(String texture){background=AspectsEvent.id(texture);return this;}
    }
    public static class Fields {
        final JsonObject row=new JsonObject();
        final JsonArray addedParents=new JsonArray();
        public Fields aspects(JsonObject aspects){row.add("aspects",AspectsEvent.quantities(aspects));return this;}
        public Fields parents(String... keys){row.add("parents",strings(keys));return this;}
        public Fields hiddenParents(String... keys){row.add("parentsHidden",strings(keys));return this;}
        public Fields addParents(String... keys){addedParents.addAll(strings(keys));return this;}
        public Fields position(int x,int y){row.addProperty("displayColumn",x);row.addProperty("displayRow",y);return this;}
        public Fields complexity(int value){if(value<0||value>3)throw new IllegalArgumentException("complexity must be 0..3");row.addProperty("complexity",value);return this;}
        public Fields warp(int value){if(value<0)throw new IllegalArgumentException("warp must be nonnegative");row.addProperty("warp",value);return this;}
        public Fields icon(String item){var stack=new JsonObject();stack.addProperty("item",AspectsEvent.id(item));row.add("icon_item",stack);return this;}
    }
    public static class Entry extends Fields {
        private final String name;
        private final Pages pages;
        Entry(String name,Category category){this.name=name;this.pages=new Pages(name);row.addProperty("key",name);row.addProperty("category",category.name);position(0,0);icon("minecraft:book");}
        public Entry pages(Consumer<Pages> build){build.accept(pages);return this;}
        @Override public Entry aspects(JsonObject values){super.aspects(values);return this;}
        @Override public Entry parents(String... values){super.parents(values);return this;}
        @Override public Entry hiddenParents(String... values){super.hiddenParents(values);return this;}
        @Override public Entry addParents(String... values){super.addParents(values);return this;}
        @Override public Entry position(int x,int y){super.position(x,y);return this;}
        @Override public Entry complexity(int n){super.complexity(n);return this;}
        @Override public Entry warp(int n){super.warp(n);return this;}
        @Override public Entry icon(String item){super.icon(item);return this;}
    }
    public static class Pages {
        private final String research;
        private final JsonArray rows=new JsonArray();
        Pages(String research){this.research=research;}
        public Pages page(JsonObject data){
            var row=data.deepCopy();if(!row.has("id"))row.addProperty("id","kubejs:"+research+"/page_"+rows.size());
            ResearchPage.decode(row);rows.add(row);return this;
        }
        public Pages text(String translationKey){var text=new JsonObject();text.addProperty("translate",translationKey);
            var row=new JsonObject();row.addProperty("type","TEXT");row.add("text",text);return page(row);}
        public Pages crafting(String id){return recipe("NORMAL_CRAFTING",id);}
        public Pages arcane(String id){return recipe("ARCANE_CRAFTING",id);}
        public Pages crucible(String id){return recipe("CRUCIBLE_CRAFTING",id);}
        public Pages infusion(String id){return recipe("INFUSION_CRAFTING",id);}
        public Pages enchantment(String id){return recipe("INFUSION_ENCHANTMENT",id);}
        private Pages recipe(String type,String id){
            var ids=new JsonArray();ids.add(AspectsEvent.id(id));var ref=new JsonObject();ref.addProperty("kind","reference");ref.addProperty("class","modern");ref.add("keys",ids);
            var row=new JsonObject();row.addProperty("type",type);row.add("recipe",ref);return page(row);
        }
    }
}
