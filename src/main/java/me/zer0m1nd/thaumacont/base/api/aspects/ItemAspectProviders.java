package me.zer0m1nd.thaumacont.base.api.aspects;

import com.google.gson.JsonObject;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectAccess;
import me.zer0m1nd.thaumacont.base.aspect.item.StackAspectBonuses;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Reload transforms and per-stack resolution with explicit pass/handled-empty and intrinsic/extra split semantics. */
public final class ItemAspectProviders {
    public record Query(ItemStack stack,ItemAspectAccess access,boolean scanning) {
        public Query {stack=stack.copy();Objects.requireNonNull(access);}
        @Override public ItemStack stack(){return stack.copy();}
    }
    public record Resolution(boolean handled,Optional<AspectAmounts> aspects,Optional<AspectAmounts> extra) {
        public Resolution(boolean handled,Optional<AspectAmounts> aspects){this(handled,aspects,Optional.empty());}
        public Resolution {aspects=aspects.map(AspectAmounts::copy);extra=extra.map(AspectAmounts::copy);}
        @Override public Optional<AspectAmounts> aspects(){return aspects.map(AspectAmounts::copy);}
        @Override public Optional<AspectAmounts> extra(){return extra.map(AspectAmounts::copy);}
        public boolean hasSplit(){return extra.isPresent();}
        public Optional<StackAspectBonuses.Split> split(){
            if(!handled)return Optional.empty();
            if(extra.isPresent())return Optional.of(new StackAspectBonuses.Split(aspects.orElseGet(AspectAmounts::new),extra.get()));
            return aspects.map(StackAspectBonuses.Split::ofIntrinsic);
        }
        public static Resolution pass(){return new Resolution(false,Optional.empty(),Optional.empty());}
        public static Resolution handled(Optional<AspectAmounts> aspects){return new Resolution(true,aspects,Optional.empty());}
        public static Resolution handledSplit(AspectAmounts intrinsic,AspectAmounts extra){
            return new Resolution(true,Optional.of(intrinsic==null?new AspectAmounts():intrinsic),
                    Optional.of(extra==null?new AspectAmounts():extra));
        }
    }
    @FunctionalInterface public interface Provider {Resolution resolve(Query query);}
    private static final ExtensionRegistry<Provider> STACKS=new ExtensionRegistry<>();
    private static final ExtensionRegistry<UnaryOperator<JsonObject>> RULES=new ExtensionRegistry<>();
    private static final ExtensionRegistry<BiConsumer<ItemStack,CompoundTag>> CACHE_KEYS=new ExtensionRegistry<>();
    private static final ExtensionRegistry<Function<ItemStack,Optional<String>>> SCAN_IDENTITIES=new ExtensionRegistry<>();
    private static final ThreadLocal<Set<String>> ACTIVE=ThreadLocal.withInitial(HashSet::new);
    private ItemAspectProviders() {}
    public static void register(String id,int priority,Provider provider){STACKS.register(id,priority,provider);}
    public static void registerRuleTransform(String id,int priority,UnaryOperator<JsonObject> transform){RULES.register(id,priority,transform);}
    public static void registerCacheKey(String id,int priority,BiConsumer<ItemStack,CompoundTag> contributor){CACHE_KEYS.register(id,priority,contributor);}
    public static void registerScanIdentity(String id,int priority,Function<ItemStack,Optional<String>> provider){SCAN_IDENTITIES.register(id,priority,provider);}
    public static JsonObject prepareRules(JsonObject source){
        JsonObject result=source.deepCopy();
        for(var entry:RULES.entries())result=Objects.requireNonNull(entry.value().apply(result.deepCopy())).deepCopy();
        return result;
    }
    public static void contributeCacheKey(ItemStack stack,CompoundTag key){
        for(var entry:CACHE_KEYS.entries())entry.value().accept(stack,key);
    }
    public static Optional<String> scanIdentity(ItemStack stack){
        for(var entry:SCAN_IDENTITIES.entries()){
            var id=entry.value().apply(stack);
            if(id!=null&&id.isPresent())return id;
        }
        return Optional.empty();
    }
    public static Resolution resolve(Query query){
        var active=ACTIVE.get();
        try {
            for(var entry:STACKS.entries())if(active.add(entry.id())){
                try {var result=Objects.requireNonNull(entry.value().resolve(query));if(result.handled())return result;}
                finally {active.remove(entry.id());}
            }
            return Resolution.pass();
        } finally {if(active.isEmpty())ACTIVE.remove();}
    }
}
