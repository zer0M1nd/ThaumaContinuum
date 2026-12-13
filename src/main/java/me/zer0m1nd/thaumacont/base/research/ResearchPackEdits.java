package me.zer0m1nd.thaumacont.base.research;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;

/** Resolve pack-authored field changes before the normal, atomic catalog/page validation. */
public final class ResearchPackEdits {
    private static final Set<String> FIELDS=Set.of("aspects","parents","parentsHidden","parentsAny","complexity","warp",
            "displayColumn","displayRow","icon_item","icon_resource","isHidden","isConcealed","isSecondary","isRound","isSpecial");
    private ResearchPackEdits() {}

    public static void apply(JsonObject data,JsonArray patches) {
        var categories=data.getAsJsonArray("categories");
        var artwork=new HashMap<String,JsonObject>();
        for (var value:categories) {
            var row=value.getAsJsonObject();
            if(!row.has("extend") || !row.get("extend").getAsBoolean())artwork.put(row.get("key").getAsString(),row);
        }
        var entries=new HashMap<String,JsonObject>();
        for (var value:categories) {
            var category=value.getAsJsonObject();
            if(category.has("extend") && category.get("extend").getAsBoolean()){
                var original=artwork.get(category.get("key").getAsString());
                if(original==null)throw new IllegalArgumentException("Unknown category to extend: "+category.get("key"));
                category.add("icon",original.get("icon"));category.add("background",original.get("background"));
            }
            for(var entry:category.getAsJsonArray("research")){
                var row=entry.getAsJsonObject();entries.put(row.get("key").getAsString(),row);
            }
        }
        var hidden=new LinkedHashSet<String>();
        for (var value:patches) {
            var patch=value.getAsJsonObject();String key=patch.get("research").getAsString();
            var row=entries.get(key);
            if(row==null)throw new IllegalArgumentException("Unknown research patch target "+key);
            if(patch.has("set")) for (var field:patch.getAsJsonObject("set").entrySet()){
                if(!FIELDS.contains(field.getKey()))throw new IllegalArgumentException("Unknown research patch field "+field.getKey()+" for "+key);
                row.add(field.getKey(),field.getValue().deepCopy());
            }
            if(patch.has("addParents")) {
                var parents=new LinkedHashSet<String>();
                if(row.has("parents"))row.getAsJsonArray("parents").forEach(parent->parents.add(parent.getAsString()));
                patch.getAsJsonArray("addParents").forEach(parent->parents.add(parent.getAsString()));
                var next=new JsonArray();parents.forEach(next::add);row.add("parents",next);
            }
            if(patch.has("hide")){
                if(patch.get("hide").getAsBoolean())hidden.add(key);else hidden.remove(key);
            }
        }
        var disabled=new JsonArray();hidden.forEach(disabled::add);data.add("packHiddenResearch",disabled);
    }

    /** The historic binding file is a map of legacy display keys to RecipeManager IDs. */
    public static JsonObject bindings(ResourceManager manager) {
        var result=new JsonObject();
        var packs=manager.listPacks().map(PackResources::packId).toList();
        var files=new ArrayList<>(manager.listResources("research_recipe_bindings",id->id.getPath().endsWith(".json")).entrySet());
        files.sort(Comparator.<Map.Entry<ResourceLocation,net.minecraft.server.packs.resources.Resource>>comparingInt(e->packs.indexOf(e.getValue().sourcePackId()))
                .thenComparing(Map.Entry::getKey));
        for(var entry:files)try(var reader=entry.getValue().openAsReader()){
            var json=JsonParser.parseReader(reader).getAsJsonObject();
            decodeBindings(json);
            json.entrySet().forEach(binding->result.add(binding.getKey(),binding.getValue()));
        }catch(Exception failure){throw new IllegalArgumentException("Invalid research recipe bindings "+entry.getKey(),failure);}
        return result;
    }
    static Map<String,List<ResourceLocation>> decodeBindings(JsonObject object){
        var result=new LinkedHashMap<String,List<ResourceLocation>>();
        if(object!=null)object.entrySet().forEach(binding->{
            if(binding.getKey().isBlank())throw new IllegalArgumentException("Empty recipe binding key");
            var ids=new ArrayList<ResourceLocation>();
            for(var value:binding.getValue().getAsJsonArray())ids.add(ResourceLocation.parse(value.getAsString()));
            result.put(binding.getKey(),List.copyOf(ids));
        });
        return Map.copyOf(result);
    }
}
