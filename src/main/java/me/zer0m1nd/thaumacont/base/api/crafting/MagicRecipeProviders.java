package me.zer0m1nd.thaumacont.base.api.crafting;

import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.world.level.Level;
import me.zer0m1nd.thaumacont.base.content.*;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Pure priority candidates preceding the ordinary recipe manager. No recipe cache survives a reload. */
public final class MagicRecipeProviders {
    private record CrucibleProvider(BiFunction<Level,CrucibleRecipe.Input,Optional<CrucibleRecipe>> match,
                                   BiFunction<Level,CrucibleRecipe.Input,Optional<CrucibleRecipe>> preview) {}
    private static final ExtensionRegistry<CrucibleProvider> CRUCIBLE=new ExtensionRegistry<>();
    private static final ExtensionRegistry<BiFunction<Level,InfusionRecipe.Input,Optional<InfusionRecipe>>> INFUSION=new ExtensionRegistry<>();
    /** Supply possible recipes for this center without rolling outputs or requiring ingredients to already be placed. */
    private static final ExtensionRegistry<BiFunction<Level,net.minecraft.world.item.ItemStack,List<InfusionRecipe>>> INFUSION_CENTERS=new ExtensionRegistry<>();
    public static void registerInfusionCenters(String id,int priority,BiFunction<Level,net.minecraft.world.item.ItemStack,List<InfusionRecipe>> candidates){
        INFUSION_CENTERS.register(id,priority,Objects.requireNonNull(candidates));
    }
    public static List<InfusionRecipe> infusionCenters(Level level,net.minecraft.world.item.ItemStack center){
        var result=new ArrayList<InfusionRecipe>();
        for(var entry:INFUSION_CENTERS.entries())for(var candidate:entry.value().apply(level,center.copy()))
            if(candidate.enabled()&&candidate.acceptsCenter(center))result.add(candidate);
        return List.copyOf(result);
    }
    private MagicRecipeProviders() {}
    public static void registerCrucible(String id,int priority,BiFunction<Level,CrucibleRecipe.Input,Optional<CrucibleRecipe>> provider){
        registerCrucible(id,priority,provider,provider);
    }
    /** Preview may return a recipe for this catalyst even when its essentia is incomplete. */
    public static void registerCrucible(String id,int priority,BiFunction<Level,CrucibleRecipe.Input,Optional<CrucibleRecipe>> provider,
                                        BiFunction<Level,CrucibleRecipe.Input,Optional<CrucibleRecipe>> preview){
        CRUCIBLE.register(id,priority,new CrucibleProvider(Objects.requireNonNull(provider),Objects.requireNonNull(preview)));
    }
    public static void registerInfusion(String id,int priority,BiFunction<Level,InfusionRecipe.Input,Optional<InfusionRecipe>> provider){INFUSION.register(id,priority,provider);}
    public static Optional<CrucibleRecipe> crucible(Level level,CrucibleRecipe.Input input){
        for(var entry:CRUCIBLE.entries()){
            var copy=new CrucibleRecipe.Input(input.getItem(0).copy(),input.aspects(),input::researchKnown);
            var candidate=Objects.requireNonNull(entry.value().match().apply(level,copy));
            if(candidate.isPresent()&&candidate.get().matches(input,level))return candidate;
        }
        return Optional.empty();
    }
    public static List<CrucibleRecipe> crucibleCandidates(Level level,CrucibleRecipe.Input input,boolean readyOnly) {
        var result=new ArrayList<CrucibleRecipe>();
        for (var entry:CRUCIBLE.entries()) {
            var copy=new CrucibleRecipe.Input(input.getItem(0).copy(),input.aspects(),input::researchKnown);
            var resolver=readyOnly?entry.value().match():entry.value().preview();
            resolver.apply(level,copy).filter(r->r.catalystMatches(input.getItem(0)) && (!readyOnly || r.matches(input,level))).ifPresent(result::add);
        }
        return result;
    }
    public static Optional<InfusionRecipe> infusion(Level level,InfusionRecipe.Input input){
        for(var entry:INFUSION.entries()){
            var candidate=Objects.requireNonNull(entry.value().apply(level,input.snapshot()));
            if(candidate.isPresent()&&candidate.get().matches(input,level))return candidate;
        }
        return Optional.empty();
    }
}
