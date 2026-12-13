package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.aspect.item.*;
import me.zer0m1nd.thaumacont.base.aspect.sync.AspectDataSet;

/** A read-only trace of the resources considered for a target in this exact snapshot. */
public final class AspectExplanation {
    private AspectExplanation(){}
    public static List<String> describe(AspectDataSet files,AspectOverrides overrides,String kind,String id,
            Predicate<String> tags,CompoundTag nbt,Map<String,String> state,Map<String,Integer> finalValues) {
        var output=new ArrayList<String>();
        var origins=files.directory("aspect_source_packs").getOrDefault("thaumacontinuum:origins",new JsonObject()).getAsJsonObject();
        if(kind.equals("item")){
            for(String dir:List.of("item_aspects","item_bonus_aspects"))files.directory(dir).forEach((file,json)->{
                var rules=ItemAspectJson.decodeKnown(json,TCAspects.catalog(),AspectRegistryTargets::item);
                if(rules.stream().anyMatch(rule->rule.matches(id,tags,nbt)))
                    output.add((file.equals(AdvancedAspectSources.RESOURCE)?"推断":dir.equals("item_aspects")?"基础（取最大值）":"附加（累加）")+" · "+source(origins,dir,file));
            });
        }else{
            for(String dir:kind.equals("block")?List.of("block_aspects","block_scan_targets"):List.of("entity_aspects","entity_aspect_contributions")){
                files.directory(dir).forEach((file,json)->{
                    var root=json.getAsJsonObject();String field=dir.equals("block_scan_targets")?"rules":"entries";
                    boolean matches=root.getAsJsonArray(field).asList().stream().map(JsonElement::getAsJsonObject).anyMatch(row->
                            row.has(kind)&&row.get(kind).getAsString().equals(id)&&(!row.has("properties")||row.getAsJsonObject("properties").entrySet().stream()
                            .allMatch(e->Objects.equals(state.get(e.getKey()),e.getValue().getAsString()))));
                    if(matches)output.add((file.equals(AdvancedAspectSources.RESOURCE)?"推断":dir.equals("entity_aspect_contributions")?"附加/条件":"基础/映射")+" · "+source(origins,dir,file));
                });
            }
        }
        if(output.isEmpty())output.add("没有匹配的显式基础文件，按物品身份、配方、动态行为或默认值计算。");
        files.directory("aspect_editor").forEach((file,json)->{
            var legacy=EditorDefinitions.decode(json);
            if(legacy.resolve(kind,id,tags).isPresent())output.add("旧编辑器覆盖 #"+legacy.order()+" · "+source(origins,"aspect_editor",file));
        });
        var matching=overrides.match(kind,id,tags,nbt);
        var set=AspectOverrides.selection(matching);
        set.ifPresent(rule->output.add("set "+rule.set()+" · "+rule.target()+" · "+rule.origin()));
        for(var rule:matching){
            if(!rule.add().isEmpty())output.add("add "+rule.add()+" · "+rule.origin());
            if(!rule.remove().isEmpty())output.add("remove "+rule.remove()+" · "+rule.origin());
        }
        output.add("最终 "+finalValues);return List.copyOf(output);
    }
    private static String source(JsonObject origins,String directory,String file){
        String key=directory+"/"+file;
        return (origins.has(key)?origins.get(key).getAsString():"runtime")+" / "+key;
    }
}
