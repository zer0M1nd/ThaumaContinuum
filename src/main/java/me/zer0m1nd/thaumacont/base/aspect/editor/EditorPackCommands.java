package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.aspect.item.*;
import me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData;
import static net.minecraft.commands.Commands.*;

final class EditorPackCommands {
    private EditorPackCommands(){}
    @FunctionalInterface private interface Action{void run(CommandSourceStack source)throws Exception;}
    private static int run(CommandSourceStack source,Action action){
        try{action.run(source);return 1;}catch(Exception error){source.sendFailure(Component.literal(String.valueOf(error.getMessage())));return 0;}
    }
    private static void say(CommandSourceStack source,String text){source.sendSuccess(()->Component.literal(text),false);}
    static void register(CommandDispatcher<CommandSourceStack> dispatcher,LiteralArgumentBuilder<CommandSourceStack> editor){
        editor.then(literal("undo").executes(c->run(c.getSource(),s->update(s,root->EditorWorldPack.change(root,"撤销",ignored->{},true),List.of()))));
        editor.then(literal("restore").then(argument("target",StringArgumentType.greedyString()).executes(c->run(c.getSource(),s->{
            String target=StringArgumentType.getString(c,"target");EditorDefinitions.validateKey(target);
            update(s,root->EditorWorldPack.change(root,"恢复 "+target,rows->rows.values().removeIf(r->r.get("target").getAsString().equals(target)),false),List.of());
        }))));
        editor.then(literal("migrate").executes(c->run(c.getSource(),s->{
            var ids=legacy(s);say(s,ids.size()+" 个已启用的旧编辑包："+ids+"。确认后执行 /thaumacontinuum aspecteditor migrate confirm");
        })).then(literal("confirm").executes(c->run(c.getSource(),EditorPackCommands::migrate))));
        editor.then(literal("export").then(literal("json").executes(c->run(c.getSource(),s->export(s,false))))
                .then(literal("kubejs").executes(c->run(c.getSource(),s->export(s,true)))));
        editor.then(literal("import").then(argument("file",StringArgumentType.word()).executes(c->run(c.getSource(),s->importFile(s,StringArgumentType.getString(c,"file"))))));
        var explain=literal("explain").then(literal("held").executes(c->run(c.getSource(),s->{
            var stack=s.getPlayerOrException().getMainHandItem();if(stack.isEmpty())throw new IllegalArgumentException("主手为空");
            explain(s,"item",ForgeRegistries.ITEMS.getKey(stack.getItem()),stack);
        })));
        for(String kind:List.of("item","block","entity"))explain.then(literal(kind).then(argument("id",net.minecraft.commands.arguments.ResourceLocationArgument.id())
            .executes(c->run(c.getSource(),s->explain(s,kind,net.minecraft.commands.arguments.ResourceLocationArgument.getId(c,"id"),ItemStack.EMPTY)))));
        dispatcher.register(literal("thaumacontinuum").then(editor).then(literal("aspects").then(explain)));
    }
    private static void update(CommandSourceStack source,AspectEditorServer.Operation operation,List<String> disable)throws Exception{
        AspectEditorServer.submit(source.getServer(),operation,disable,(ok,text)->{if(ok)say(source,text);else source.sendFailure(Component.literal(text));});
    }
    private static List<String> legacy(CommandSourceStack source){
        return source.getServer().getPackRepository().getSelectedIds().stream().filter(id->id.matches("file/tc4_aspects_[0-9]{19}_.+")).toList();
    }
    private static void migrate(CommandSourceStack source)throws Exception{
        var ids=legacy(source);if(ids.isEmpty()){say(source,"没有启用的旧编辑包。");return;}
        var files=new TreeMap<ResourceLocation,JsonElement>();
        var resources=source.getServer().getResourceManager().listResources("aspect_editor",id->id.getPath().endsWith(".json"));
        for(var entry:resources.entrySet())if(ids.contains(entry.getValue().sourcePackId())){
            try(var reader=entry.getValue().openAsReader()){files.put(entry.getKey(),JsonParser.parseReader(reader));}
        }
        if(files.isEmpty())throw new IllegalArgumentException("没有可迁移的旧文件");
        // Retain each original order rather than flattening all edits into the newest save.
        var edits=new LinkedHashMap<String,JsonObject>();
        for(var legacy:files.values().stream().map(EditorDefinitions::decode).sorted(Comparator.comparingLong(EditorDefinitions::order)).toList()){
            legacy.entries().forEach((key,amounts)->{
                var row=EditorWorldPack.set(key,null,amounts);row.addProperty("legacy_order",legacy.order());edits.remove(key);edits.put(key,row);
            });
        }
        int index=0;
        for(var row:edits.values())row.addProperty("legacy_index",index++);
        update(source,root->EditorWorldPack.migrate(root,"迁移 "+ids.size()+" 个旧包",edits),ids);
    }
    private static Path exchange(CommandSourceStack source)throws Exception{
        var folder=source.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().resolve("thaumacontinuum_aspect_io");
        if(Files.isSymbolicLink(folder))throw new IllegalArgumentException("Invalid import/export directory");
        return Files.createDirectories(folder);
    }
    private static void export(CommandSourceStack source,boolean script)throws Exception{
        var rows=EditorWorldPack.rows(source.getServer().getWorldPath(LevelResource.DATAPACK_DIR));
        var file=Files.createTempFile(exchange(source),"aspect_overrides_",script?".js":".json");
        var root=new JsonObject();root.addProperty("format",1);root.add("entries",rows);
        var pretty=new GsonBuilder().setPrettyPrinting().create();
        if(script){
            var content=new StringBuilder("ThaumaContinuumEvents.aspects(event => {\n");
            for(var row:rows)content.append("  event.overrideEntry(").append(row).append(")\n");
            content.append("})\n");Files.writeString(file,content);
        }else Files.writeString(file,pretty.toJson(root));
        say(source,file.toString());
    }
    private static void importFile(CommandSourceStack source,String name)throws Exception{
        if(!name.matches("[A-Za-z0-9_-]+\\.json"))throw new IllegalArgumentException("Invalid JSON file name");
        var file=exchange(source).resolve(name);
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>EditorUpload.LIMIT)throw new IllegalArgumentException("Missing or oversized file");
        JsonArray rows;try(var reader=Files.newBufferedReader(file)){
            var json=JsonParser.parseReader(reader).getAsJsonObject();if(json.get("format").getAsInt()!=1)throw new IllegalArgumentException("Unsupported format");
            rows=json.getAsJsonArray("entries");
        }
        if(rows.size()>EditorDefinitions.MAX_ENTRIES)throw new IllegalArgumentException("Too many rows");
        for(var value:rows)EditorWorldPack.validateDraft(value.getAsJsonObject());
        update(source,root->EditorPackStore.write(root,"导入","admin",rows),List.of());
    }
    private static void explain(CommandSourceStack source,String kind,ResourceLocation id,ItemStack held)throws Exception{
        if(!AspectRegistryTargets.editor(kind,id.toString()))throw new IllegalArgumentException("Unknown "+kind+" "+id);
        Predicate<String> tags;net.minecraft.nbt.CompoundTag nbt=null;Map<String,String> properties=Map.of();AspectAmounts amounts;
        var files=ServerAspectData.snapshot();
        switch(kind){
            case "item"->{
                var stack=held.isEmpty()?new ItemStack(ForgeRegistries.ITEMS.getValue(id)):held;nbt=stack.getTag();
                tags=t->stack.is(net.minecraft.tags.ItemTags.create(ResourceLocation.parse(t)));
                amounts=ItemStackAspects.resolve(stack).orElseGet(AspectAmounts::new);
            }
            case "block"->{
                var state=ForgeRegistries.BLOCKS.getValue(id).defaultBlockState();tags=EditorResources.blockTags(state);properties=BlockScanTargets.properties(state);
                amounts=me.zer0m1nd.thaumacont.base.research.ScanTargetResolver.blockState(state).map(me.zer0m1nd.thaumacont.base.research.ScanTarget::aspects).orElseGet(AspectAmounts::new);
            }
            case "entity"->{
                var type=ForgeRegistries.ENTITY_TYPES.getValue(id);tags=EditorResources.entityTags(type);
                var base=EditorResources.entity(type).or(()->new EditorEntityDefaults(files,TCAspects.catalog(),k->true).preview(id.toString()));
                amounts=AspectOverrides.apply(EditorResources.overrides().match(kind,id.toString(),tags,null),()->base,TCAspects.catalog()).orElseGet(AspectAmounts::new);
            }
            default->throw new IllegalArgumentException(kind);
        }
        say(source,kind+":"+id);
        AspectExplanation.describe(files,EditorResources.overrides(),kind,id.toString(),tags,nbt,properties,EditorDefinitions.values(amounts)).forEach(line->say(source,line));
    }
}
