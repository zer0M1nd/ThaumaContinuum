package me.zer0m1nd.thaumacont.base.debug;

import com.google.gson.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.entity.*;
import me.zer0m1nd.thaumacont.base.aspect.item.*;

/** Read-only snapshot of loaded registry/data values, with isolated client-evaluator parity checks. */
public class AspectTableExportCommand {
    public static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack,?> tree(){
        return Commands.literal("export_aspect_table").then(Commands.argument("name",StringArgumentType.word()).executes(c->{try{return export(c.getSource(),StringArgumentType.getString(c,"name"));}catch(Exception e){me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.error("Aspect export failed",e);c.getSource().sendFailure(Component.literal("Aspect export failed: "+e.getMessage()));return 0;}}));
    }
    public static String complex(ItemStack stack){
        var item=stack.getItem();
        if(item instanceof PotionItem || item==Items.TIPPED_ARROW)return "potion";
        if(item instanceof SpawnEggItem)return "entity_variant";
        if(item instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem)return "wand_parts";
        if(item instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem)return "stored_aspects";
        if(item instanceof me.zer0m1nd.thaumacont.base.content.ItemMirrorItem || item instanceof me.zer0m1nd.thaumacont.base.content.EssentiaMirrorItem || item instanceof me.zer0m1nd.thaumacont.base.content.SinisterStoneItem)return "linked_metadata";
        if(item==Items.FILLED_MAP || item==Items.ENCHANTED_BOOK || item==Items.FIREWORK_ROCKET || item==Items.FIREWORK_STAR)return "nbt_variant";
        return null;
    }
    private static JsonObject values(AspectAmounts amounts){
        var row=new JsonObject();if(amounts!=null)amounts.view().forEach((a,n)->row.addProperty(a.tag(),n));return row;
    }
    public static int export(CommandSourceStack source,String name)throws java.io.IOException{
        if(!name.matches("[A-Za-z0-9_-]{1,64}"))throw new IllegalArgumentException("Use a simple export name");
        var dir=source.getServer().getWorldPath(LevelResource.ROOT).resolve("aspect-exports").resolve(name);
        if(Files.exists(dir))throw new IllegalArgumentException("Export exists: "+dir);
        Files.createDirectories(dir);
        var root=new JsonObject();root.addProperty("format",2);root.addProperty("created",java.time.Instant.now().toString());
        var snapshot=me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.snapshot();
        var frames=me.zer0m1nd.thaumacont.base.aspect.sync.AspectDataTransfer.encode(snapshot.files());
        var receiver=new me.zer0m1nd.thaumacont.base.aspect.sync.AspectDataTransfer.Receiver();Map<String,String> received=null;
        for(int i=0;i<frames.size();i++)received=receiver.accept(i,frames.size(),frames.get(i)).orElse(received);
        if(!snapshot.files().equals(received))throw new IllegalStateException("Aspect snapshot transfer mismatch");
        var local=new me.zer0m1nd.thaumacont.base.aspect.sync.AspectCalculationData(new me.zer0m1nd.thaumacont.base.aspect.sync.AspectDataSet(received),me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog(),
                (id,tag)->ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(id)).builtInRegistryHolder().is(net.minecraft.tags.ItemTags.create(new net.minecraft.resources.ResourceLocation(tag))));
        var mods=new JsonObject();ModList.get().getMods().forEach(m->mods.addProperty(m.getModId(),m.getVersion().toString()));root.add("mods",mods);
        var items=new JsonArray();var itemCsv=new StringBuilder("id,status,intrinsic,extra,aspects\n");
        var missingItems=new ArrayList<String>();int itemCovered=0;
        for(var id:ForgeRegistries.ITEMS.getKeys().stream().sorted().toList()){
            var item=ForgeRegistries.ITEMS.getValue(id);
            if(item==Items.AIR)continue;
            var stack=new ItemStack(item);var row=new JsonObject();row.addProperty("id",id.toString());
            var reason=complex(stack);row.addProperty("complex",reason!=null);if(reason!=null)row.addProperty("excluded_reason",reason);
            row.addProperty("class",stack.getItem().getClass().getName());
            row.addProperty("direct_rule_count",ItemAspects.directResolver().rules(id.toString()).size());
            row.addProperty("nbt_rule_count",ItemAspects.directResolver().rules(id.toString()).stream().filter(r->!r.nbt().isEmpty()).count());
            var split=stack.isEmpty()?Optional.<StackAspectBonuses.Split>empty():ItemStackAspects.resolveSplit(stack);
            var clientSplit=stack.isEmpty()?Optional.<StackAspectBonuses.Split>empty():ItemStackAspects.resolveSplit(stack,local);
            var intrinsic=split.map(StackAspectBonuses.Split::intrinsic).orElse(null);
            var extra=split.map(StackAspectBonuses.Split::extra).orElse(null);
            var total=split.map(StackAspectBonuses.Split::total).orElse(null);
            var clientTotal=clientSplit.map(StackAspectBonuses.Split::total).orElse(null);
            if(!values(total).equals(values(clientTotal))||!values(intrinsic).equals(values(clientSplit.map(StackAspectBonuses.Split::intrinsic).orElse(null))))
                throw new IllegalStateException("Client/server aspect mismatch: "+id+" server="+values(intrinsic)+"/"+values(extra)+" client="+values(clientSplit.map(StackAspectBonuses.Split::intrinsic).orElse(null))+"/"+values(clientSplit.map(StackAspectBonuses.Split::extra).orElse(null)));
            row.add("intrinsic",values(intrinsic));row.add("extra",values(extra));row.add("aspects",values(total));
            boolean hasAspects=total!=null&&!total.isEmpty();
            row.addProperty("defined",split.isPresent());row.addProperty("non_empty",hasAspects);
            if(hasAspects)itemCovered++;else missingItems.add(id.toString());
            row.add("base",values(ItemAspects.baseSession().base(id.toString()).orElse(null)));
            items.add(row);itemCsv.append(id).append(',').append(reason==null?"simple":reason).append(',').append(csv(row.get("intrinsic").toString())).append(',').append(csv(row.get("extra").toString())).append(',').append(csv(row.get("aspects").toString())).append('\n');
        }
        root.add("items",items);
        var variants=new JsonArray();var variantCsv=new StringBuilder("id,selector,witness_snbt,intrinsic,extra,aspects\n");
        var serverCache=new ItemAspectCache(ItemAspectAccess.SERVER);var clientCache=new ItemAspectCache(local);
        for(var id:ForgeRegistries.ITEMS.getKeys().stream().sorted().toList()) {
            var predicates=new LinkedHashSet<ItemNbtPredicate>();
            ItemAspects.directResolver().rules(id.toString()).forEach(r->{if(!r.nbt().isEmpty())predicates.add(r.nbt());});
            ItemStackAspects.equipmentResolver().rules(id.toString()).forEach(r->{if(!r.nbt().isEmpty())predicates.add(r.nbt());});
            for(var predicate:predicates) {
                var stack=new ItemStack(ForgeRegistries.ITEMS.getValue(id));stack.setTag(predicate.example());
                var actual=ItemStackAspects.resolveSplit(stack).orElse(StackAspectBonuses.Split.EMPTY);
                var client=ItemStackAspects.resolveSplit(stack,local).orElse(StackAspectBonuses.Split.EMPTY);
                if(!values(actual.total()).equals(values(client.total())))throw new IllegalStateException("Client/server NBT aspect mismatch: "+id+" "+predicate.canonical());
                if(!values(actual.total()).equals(values(serverCache.resolve(stack).amounts())) || !values(client.total()).equals(values(clientCache.resolve(stack).amounts())))
                    throw new IllegalStateException("NBT cache mismatch: "+id+" "+predicate.canonical());
                var key=ItemAspectCache.key(stack,local);var identity=ItemStackAspects.scanHash(stack,local);
                var renamed=stack.copy();renamed.getOrCreateTag().putString("omniverse_export_unrelated","ignored");
                boolean callback=stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem && stack.getItem().getClass()!=me.zer0m1nd.thaumacont.base.content.CastingWandItem.class;
                if(!callback&&!key.equals(ItemAspectCache.key(renamed,local)) || !identity.equals(ItemStackAspects.scanHash(renamed,local)))
                    throw new IllegalStateException("Unrelated NBT changed selector identity: "+id);
                var row=new JsonObject();row.addProperty("id",id.toString());row.add("nbt",predicate.json());row.addProperty("witness_snbt",stack.getTag().toString());row.addProperty("full_nbt_callback_cache",callback);
                row.add("intrinsic",values(actual.intrinsic()));row.add("extra",values(actual.extra()));row.add("aspects",values(actual.total()));variants.add(row);
                variantCsv.append(id).append(',').append(csv(predicate.canonical())).append(',').append(csv(stack.getTag().toString())).append(',').append(csv(values(actual.intrinsic()).toString())).append(',').append(csv(values(actual.extra()).toString())).append(',').append(csv(values(actual.total()).toString())).append('\n');
            }
        }
        root.add("nbt_variants",variants);root.addProperty("nbt_cache_parity",true);root.addProperty("nbt_variant_scope","One concrete witness per loaded NBT selector; arbitrary NBT and overlapping-selector combinations are not exhaustively enumerated.");
        var blocks=new JsonArray();var blockCsv=new StringBuilder("id,state,item,source,aspects\n");
        var missingBlocks=new ArrayList<String>();int blockCovered=0;
        for(var id:ForgeRegistries.BLOCKS.getKeys().stream().sorted().toList()){
            var block=ForgeRegistries.BLOCKS.getValue(id);
            if(block.defaultBlockState().isAir())continue;
            var row=new JsonObject();row.addProperty("id",id.toString());
            var item=block.asItem();String itemId=ForgeRegistries.ITEMS.getKey(item).toString();row.addProperty("item",itemId);
            var defaultState=block.defaultBlockState();
            var states=new JsonArray();
            boolean anyStateHasAspects=false;
            // Export default state + distinct aspect states without exploding huge blockstate spaces into multi-GB JSON.
            var defaultMapped=BlockScanTargets.target(defaultState);
            var defaultExplicit=BlockAspects.resolve(defaultState);
            if(!defaultExplicit.map(AspectTableExportCommand::values).equals(local.blockAspects().resolve(id.toString(),BlockScanTargets.properties(defaultState)).map(AspectTableExportCommand::values)))
                throw new IllegalStateException("Client/server block definition mismatch: "+defaultState);
            String defaultMode=defaultExplicit.isPresent()?"explicit":defaultMapped.isPresent()?"mapping":item!=Items.AIR?"item":"empty";
            var defaultAmounts=defaultExplicit.orElseGet(()->defaultMapped.isPresent()?BlockScanTargets.aspects(defaultMapped.get()):item!=Items.AIR?ItemStackAspects.resolve(new ItemStack(item)).orElseGet(AspectAmounts::new):new AspectAmounts());
            if(!defaultAmounts.isEmpty())anyStateHasAspects=true;
            var defaultVal=new JsonObject();var defaultProps=new JsonObject();BlockScanTargets.properties(defaultState).forEach(defaultProps::addProperty);
            defaultVal.add("properties",defaultProps);defaultVal.addProperty("source",defaultMode);defaultVal.add("aspects",values(defaultAmounts));
            states.add(defaultVal);
            blockCsv.append(id).append(',').append(csv(defaultProps.toString())).append(',').append(itemId).append(',').append(defaultMode).append(',').append(csv(defaultVal.get("aspects").toString())).append('\n');
            row.addProperty("source",defaultMode);row.add("aspects",values(defaultAmounts));row.add("states",states);
            blocks.add(row);
            if(anyStateHasAspects)blockCovered++;else missingBlocks.add(id.toString());
        }
        root.add("blocks",blocks);root.addProperty("block_scope","Default state per registered non-air block; static scan mappings/item fallback. Live node/container/custom world callbacks are not materialized.");
        var entities=new JsonArray();var entityCsv=new StringBuilder("id,defined,aspects\n");
        var missingEntities=new ArrayList<String>();int entityCovered=0;
        var entityResolver=EntityAspects.resolver();
        for(var id:ForgeRegistries.ENTITY_TYPES.getKeys().stream().sorted().toList()){
            String key=id.toString();
            var row=new JsonObject();row.addProperty("id",key);
            Optional<AspectAmounts> resolved;
            if(key.equals("minecraft:player")){
                resolved=Optional.of(entityResolver.applyMinimums(key,new AspectAmounts().add(me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().require("humanus"),4)));
            }else{
                var facts=new EntityFacts(key,null,false,false,false,false,true,0,"WOOD");
                resolved=entityResolver.resolve(facts).map(EntityAspectResolver.Result::aspects);
                if(resolved.isEmpty()){
                    resolved=entityResolver.rules().stream().filter(r->r.entity().equals(key)).findFirst().map(r->r.amounts(me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog()));
                }
            }
            var rules=me.zer0m1nd.thaumacont.base.aspect.editor.EditorResources.overrides().match("entity",key,me.zer0m1nd.thaumacont.base.aspect.editor.EditorResources.entityTags(ForgeRegistries.ENTITY_TYPES.getValue(id)),null);
            if(!rules.isEmpty()){
                var baseResolved=resolved;
                resolved=me.zer0m1nd.thaumacont.base.aspect.editor.AspectOverrides.apply(rules,()->baseResolved,me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog());
            }
            var amounts=resolved.orElseGet(AspectAmounts::new);
            boolean has=!amounts.isEmpty();
            row.addProperty("defined",has);row.add("aspects",values(amounts));
            entities.add(row);
            entityCsv.append(key).append(',').append(has).append(',').append(csv(row.get("aspects").toString())).append('\n');
            if(has)entityCovered++;else missingEntities.add(key);
        }
        root.add("entities",entities);
        var summary=new JsonObject();
        summary.addProperty("items_total",items.size());summary.addProperty("items_covered",itemCovered);summary.addProperty("items_missing",missingItems.size());
        summary.addProperty("blocks_total",blocks.size());summary.addProperty("blocks_covered",blockCovered);summary.addProperty("blocks_missing",missingBlocks.size());
        summary.addProperty("entities_total",entities.size());summary.addProperty("entities_covered",entityCovered);summary.addProperty("entities_missing",missingEntities.size());
        var missingObj=new JsonObject();
        var mi=new JsonArray();missingItems.forEach(mi::add);missingObj.add("items",mi);
        var mb=new JsonArray();missingBlocks.forEach(mb::add);missingObj.add("blocks",mb);
        var missingEntityIds = new JsonArray();
        missingEntities.forEach(missingEntityIds::add);
        missingObj.add("entities",missingEntityIds);
        summary.add("missing",missingObj);
        root.add("summary",summary);
        root.addProperty("client_evaluator_parity",true);root.addProperty("sync_frames",frames.size());
        var gson=new GsonBuilder().setPrettyPrinting().create();Files.writeString(dir.resolve("table.json"),gson.toJson(root),StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("summary.json"),gson.toJson(summary),StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("items.csv"),itemCsv,StandardCharsets.UTF_8);Files.writeString(dir.resolve("blocks.csv"),blockCsv,StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("entities.csv"),entityCsv,StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("nbt-variants.csv"),variantCsv,StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("resources.json"),gson.toJson(me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.snapshot().files()),StandardCharsets.UTF_8);
        String msg="ASPECT_EXPORT_OK items="+itemCovered+"/"+items.size()+" blocks="+blockCovered+"/"+blocks.size()+" entities="+entityCovered+"/"+entities.size()+": "+dir.toAbsolutePath();
        source.sendSuccess(()->Component.literal(msg),false);return items.size();
    }
    private static String csv(String s){return "\""+s.replace("\"","\"\"")+"\"";}
}
