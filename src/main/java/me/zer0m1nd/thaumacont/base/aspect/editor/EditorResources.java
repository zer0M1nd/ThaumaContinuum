package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.*;

public class EditorResources {
    private static volatile EditorDefinitions server=EditorDefinitions.EMPTY;
    private static volatile AspectOverrides overrides=AspectOverrides.EMPTY;
    public static AspectOverrides overrides(){return overrides;}
    public static java.util.function.Predicate<String> entityTags(net.minecraft.world.entity.EntityType<?> type) {
        return key -> type.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, ResourceLocation.parse(key)));
    }
    public static java.util.function.Predicate<String> blockTags(BlockState state) {
        return key -> state.is(net.minecraft.tags.BlockTags.create(ResourceLocation.parse(key)));
    }
    public static EditorDefinitions server(){return server;}
    public static void clear(){server=EditorDefinitions.EMPTY;overrides=AspectOverrides.EMPTY;}
    public static EditorDefinitions load(ResourceManager manager){
        var files=new TreeMap<ResourceLocation,JsonElement>();
        manager.listResources("aspect_editor",id->id.getPath().endsWith(".json")).forEach((id,resource)->{
            try(var reader=resource.openAsReader()){
                String path=id.getPath();files.put(new ResourceLocation(id.getNamespace(),path.substring(14,path.length()-5)),JsonParser.parseReader(reader));
            }catch(IOException error){throw new IllegalArgumentException("Cannot load aspect editor resource "+id,error);}
        });
        me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("aspect_editor",files);
        var sources=new ArrayList<>(files.values());sources.addAll(loadOverrides(manager));
        var definitions=EditorDefinitions.merge(sources).filtered(TCAspects.catalog(),me.zer0m1nd.thaumacont.base.aspect.item.AspectRegistryTargets::editor);validate(definitions);server=definitions;
        return definitions;
    }

    private static List<JsonElement> loadOverrides(ResourceManager manager) {
        var problems=new ArrayList<String>();
        var packs=manager.listPacks().map(net.minecraft.server.packs.PackResources::packId).toList();
        var inputs=new TreeMap<ResourceLocation,JsonElement>();
        manager.listResources("aspect_overrides",id -> id.getPath().endsWith(".json")).forEach((id,resource) -> {
            String pack=resource.sourcePackId();
            try (var reader=resource.openAsReader()) {
                var json=JsonParser.parseReader(reader).getAsJsonObject();
                json.addProperty("_tc4_pack",pack);
                json.addProperty("_tc4_rank",packs.indexOf(pack));
                inputs.put(ResourceLocation.parse(id.getNamespace()+":"+id.getPath().substring("aspect_overrides/".length(),id.getPath().length()-5)),json);
            } catch (Exception error) {problems.add(pack+" / "+id+": "+error.getMessage());}
        });
        var named=new TreeMap<String,JsonElement>(); inputs.forEach((id,json) -> named.put(id.toString(),json));
        overrides=AspectOverrides.read(named,TCAspects.catalog(),me.zer0m1nd.thaumacont.base.aspect.item.AspectRegistryTargets::editor,problems::add);
        var migrated=EditorDefinitions.migrated(inputs.values(),problems::add);
        me.zer0m1nd.thaumacont.base.api.data.PackDataProblems.replace("aspect_overrides",problems);
        me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("aspect_overrides",inputs);
        var origins=new JsonObject();
        for (String directory:List.of("item_aspects","item_bonus_aspects","block_aspects","entity_aspects","entity_aspect_contributions","block_scan_targets","aspect_editor")) {
            manager.listResources(directory,id->id.getPath().endsWith(".json")).forEach((id,r)->{
                String path=id.getPath();origins.addProperty(directory+"/"+id.getNamespace()+":"+path.substring(directory.length()+1,path.length()-5),r.sourcePackId());
            });
        }
        me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("aspect_source_packs",Map.of(ResourceLocation.parse("thaumacontinuum:origins"),origins));
        return migrated;
    }
    public static void validate(EditorDefinitions definitions){
        definitions.validateAspects(TCAspects.catalog());
        for(String key:definitions.entries().keySet()){
            int separator=key.indexOf(':');String kind=key.substring(0,separator);var id=new ResourceLocation(key.substring(separator+1));
            if(kind.equals("item")&&(!ForgeRegistries.ITEMS.containsKey(id)||id.toString().equals("minecraft:air")))throw new IllegalArgumentException("Unknown item "+id);
            if(kind.equals("block")&&!ForgeRegistries.BLOCKS.containsKey(id))throw new IllegalArgumentException("Unknown block "+id);
            if(kind.equals("entity")&&!ForgeRegistries.ENTITY_TYPES.containsKey(id))throw new IllegalArgumentException("Unknown entity "+id);
        }
    }
    public static Optional<AspectAmounts> block(BlockState state){
        var id=ForgeRegistries.BLOCKS.getKey(state.getBlock()).toString();
        return server.resolve("block",id,tag->state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,new ResourceLocation(tag))))
                .map(v->EditorDefinitions.amounts(v,TCAspects.catalog()));
    }
    public static Optional<AspectAmounts> entity(net.minecraft.world.entity.EntityType<?> type){
        return server.get("entity:"+ForgeRegistries.ENTITY_TYPES.getKey(type)).map(v->EditorDefinitions.amounts(v,TCAspects.catalog()));
    }
}
