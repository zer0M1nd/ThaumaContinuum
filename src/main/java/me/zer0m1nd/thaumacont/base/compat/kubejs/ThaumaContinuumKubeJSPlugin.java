package me.zer0m1nd.thaumacont.base.compat.kubejs;

import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.bindings.event.ServerEvents;
import dev.latvian.mods.kubejs.recipe.NamespaceFunction;
import dev.latvian.mods.kubejs.recipe.RecipesEventJS;
import dev.latvian.mods.kubejs.recipe.schema.RecipeComponentFactoryRegistryEvent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeNamespace;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import dev.latvian.mods.kubejs.server.DataExport;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Scriptable;
import dev.latvian.mods.rhino.util.wrap.TypeWrappers;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import me.zer0m1nd.thaumacont.base.compat.kubejs.component.AspectCosts;
import me.zer0m1nd.thaumacont.base.api.aspects.Aspect;
import me.zer0m1nd.thaumacont.base.api.aspects.AspectList;

public class ThaumaContinuumKubeJSPlugin extends KubeJSPlugin {
    public void registerEvents() {
        var group = ThaumaContinuumEvents.GROUP;
        AspectsEvent.register(group);
        ResearchDataEvent.register(group);
        RuntimeScripts.register(group);
        group.register();
    }
    public void initStartup() {
        RuntimeScripts.initStartup();
        MinecraftForge.EVENT_BUS.addListener(this::started);
        MinecraftForge.EVENT_BUS.addListener(this::synced);
    }
    private void started(ServerStartedEvent event) { ThaumaContinuumSchemas.RESEARCH.validate(); }
    private void synced(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) ThaumaContinuumSchemas.RESEARCH.validate();
    }

    /** ServerScriptManager has loaded this generation's listeners by the time HIGH_DATA is posted. */
    public static void onServerData(BindingsEvent bindings, Consumer<DataPackEventJS> writer) {
        if (bindings.getType() == ScriptType.SERVER) {
            ServerEvents.HIGH_DATA.listenJava(ScriptType.SERVER, null, raw -> {
                writer.accept((DataPackEventJS) raw);
                return null;
            });
        }
    }
    public void registerBindings(BindingsEvent event) {
        RuntimeScripts.bind(event);
        if (event.getType() == ScriptType.SERVER) {
            ThaumaContinuumSchemas.RESEARCH.reset();
            ServerEvents.RECIPES.listenJava(ScriptType.SERVER, null, raw -> {
                addRecipeAliases((RecipesEventJS) raw);
                return null;
            });
        }
        onServerData(event, pack -> {
            AspectsEvent.generate(pack);
            ResearchDataEvent.generate(pack);
            RuntimeScripts.generate(pack);
        });
    }
    private static void addRecipeAliases(RecipesEventJS event) {
        var functions = event.getRecipes();
        if (!(functions.get("thaumacontinuum") instanceof NamespaceFunction original)) return;
        // KubeJS 6 resolves nested recipe names through this callable object's get method.
        var schemas = RecipeNamespace.getAll().get("thaumacontinuum");
        functions.put("thaumacontinuum", new NamespaceFunction(schemas, Map.of()) {
            @Override public Object get(Context context, String name, Scriptable start) {
                return original.get(context, switch (name) {
                    case "infernalBonus" -> "infernal_bonus";
                    case "infusionEnchantment" -> "infusion";
                    default -> name;
                }, start);
            }
        });
    }
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) { ThaumaContinuumSchemas.register(event); }
    public void registerRecipeComponents(RecipeComponentFactoryRegistryEvent event) { ThaumaContinuumSchemas.registerComponents(event); }
    public void registerTypeWrappers(ScriptType type, TypeWrappers wrappers) {
        wrappers.registerSimple(Aspect.class, value -> Aspect.wrap(me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().require(value.toString())));
        wrappers.registerSimple(AspectList.class, value -> {
            if (value instanceof AspectList list) return list.copy();
            var list = new AspectList();
            AspectCosts.amounts(value, false).entrySet().forEach(e -> list.add(Aspect.of(e.getKey()), e.getValue().getAsInt()));
            return list;
        });
    }
    public void exportServerData(DataExport export) { AspectsEvent.export(export); }
}
