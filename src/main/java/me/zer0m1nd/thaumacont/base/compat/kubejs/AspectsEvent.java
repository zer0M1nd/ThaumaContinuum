package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.*;
import dev.latvian.mods.kubejs.event.*;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import dev.latvian.mods.kubejs.server.DataExport;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.editor.*;
import me.zer0m1nd.thaumacont.base.aspect.item.*;

/** Authoring runs during server_scripts on every reload and emits ordinary datapack resources. */
public class AspectsEvent extends EventJS {
    private static EventHandler handler;
    private final Map<String,JsonArray> directories=new LinkedHashMap<>();
    public static void register(EventGroup group){handler=group.server("aspects",()->AspectsEvent.class);}
    public static void generate(DataPackEventJS pack) {
        if (!handler.hasListeners()) return;
        var event=new AspectsEvent();
        handler.post(event);
        event.directories.forEach((dir,rows)->{
            var file=new JsonObject();file.addProperty("format",1);file.add("entries",rows);
            pack.addJson(ResourceLocation.parse("kubejs:"+dir+"/thaumacontinuum_scripts"),file);
        });
    }

    static JsonObject checkedAmounts(JsonObject input) {
        var json=new JsonObject();
        AspectOverrides.quantities(input,TCAspects.catalog(),false).forEach(json::addProperty);
        return json;
    }
    private void append(String directory,JsonObject row){directories.computeIfAbsent(directory,k->new JsonArray()).add(row);}
    static String id(String raw) {
        var parsed=ResourceLocation.tryParse(raw);
        if(parsed==null || !raw.contains(":"))throw new IllegalArgumentException("Expected namespaced ID: "+raw);
        return parsed.toString();
    }
    static JsonArray quantities(JsonObject input) {
        var result=new JsonArray();
        checkedAmounts(input).entrySet().forEach(amount->{var value=new JsonObject();value.addProperty("aspect",amount.getKey());
            value.add("amount",amount.getValue());result.add(value);});
        return result;
    }
    private static String target(String kind,String raw) {
        boolean tag=raw.startsWith("#");
        return (tag?kind+"_tag":kind)+":"+id(tag?raw.substring(1):raw);
    }
    private void base(String directory,String raw,JsonObject nbt,JsonObject amounts) {
        boolean tag=raw.startsWith("#");
        String id=id(tag?raw.substring(1):raw);
        if (!tag && !AspectRegistryTargets.item(id)) throw new IllegalArgumentException("Unknown item "+id);
        var row=new JsonObject();var items=new JsonArray();items.add(tag?"*":id);row.add("items",items);
        if(tag)row.addProperty("required_tag",id);
        if(nbt!=null)row.add("nbt",new ItemNbtPredicate(nbt).json());
        row.add("aspects",quantities(amounts));append(directory,row);
    }
    public void item(String item,JsonObject aspects){base("item_aspects",item,null,aspects);}
    public void items(String itemOrTag,JsonObject aspects){item(itemOrTag,aspects);}
    public void itemNbt(String item,JsonObject nbt,JsonObject aspects){base("item_aspects",item,nbt,aspects);}
    public void bonus(String itemOrTag,JsonObject aspects){base("item_bonus_aspects",itemOrTag,null,aspects);}
    public void block(String block,JsonObject aspects){
        if(!AspectRegistryTargets.block(id(block)))throw new IllegalArgumentException("Unknown block "+block);
        var row=new JsonObject();row.addProperty("block",block);row.add("aspects",checkedAmounts(aspects));append("block_aspects",row);
    }
    public void entity(String entity,JsonObject aspects){
        if(!ForgeRegistries.ENTITY_TYPES.containsKey(ResourceLocation.parse(id(entity))))throw new IllegalArgumentException("Unknown entity "+entity);
        if(aspects.size()==0)throw new IllegalArgumentException("Entity base aspects are empty; use overrideEntry to clear a target");
        var row=new JsonObject();row.addProperty("entity",entity);row.addProperty("legacy_name",entity);
        row.addProperty("variant","any");row.addProperty("legacy_qualifier","");row.addProperty("merge_base",true);
        row.add("aspects",quantities(aspects));append("entity_aspects",row);
    }
    public void override(String item,JsonObject aspects){set(target("item",item),null,aspects);}
    public void overrideNbt(String item,JsonObject nbt,JsonObject aspects){set(target("item",item),nbt,aspects);}
    public void overrideEntityTag(String tag,JsonObject aspects){set("entity_tag:"+id(tag.startsWith("#")?tag.substring(1):tag),null,aspects);}
    public void clear(String item){override(item,new JsonObject());}
    public void adjust(String item,JsonObject changes){
        var row=changes.deepCopy();row.addProperty("target",target("item",item));overrideEntry(row);
    }
    /** The public JSON format, including block/entity tags, is accepted for editor imports. */
    public void overrideEntry(JsonObject row){
        if(!row.has("legacy_order"))AspectOverrides.parse(row,0,0,"kubejs","server_scripts",0,TCAspects.catalog(),AspectRegistryTargets::editor);
        else {var values=AspectOverrides.quantities(row.getAsJsonObject("set"),TCAspects.catalog(),false);new EditorDefinitions(Map.of(row.get("target").getAsString(),values),row.get("legacy_order").getAsBigDecimal().longValueExact());}
        append("aspect_overrides",row.deepCopy());
    }
    private void set(String target,JsonObject nbt,JsonObject aspects){
        var row=new JsonObject();row.addProperty("target",target);row.add("set",aspects);
        if(nbt!=null)row.add("nbt",nbt);overrideEntry(row);
    }

    public static void export(DataExport output){
        var rows=new JsonObject();
        for(var item:ForgeRegistries.ITEMS)if(item!=Items.AIR){
            var stack=new ItemStack(item);var amounts=new JsonObject();
            ItemStackAspects.resolve(stack).ifPresent(a->EditorDefinitions.values(a).forEach(amounts::addProperty));
            rows.add(ForgeRegistries.ITEMS.getKey(item).toString(),amounts);
        }
        output.addJson("thaumacontinuum/item_aspects.json",rows);
        var research=me.zer0m1nd.thaumacont.base.research.ResearchDefinitions.server();
        if(research!=null){
            var keys=new JsonObject();
            for(var category:research.catalog().categories()){
                var entries=new JsonArray();
                category.research().stream().map(me.zer0m1nd.thaumacont.base.research.ResearchDefinition::key).sorted().forEach(entries::add);
                keys.add(category.key(),entries);
            }
            output.addJson("thaumacontinuum/research_keys.json",keys);
        }
    }
}
