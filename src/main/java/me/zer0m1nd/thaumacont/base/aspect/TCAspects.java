package me.zer0m1nd.thaumacont.base.aspect;

import java.util.EnumMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.RegistryBuilder;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="thaumacontinuum")
public  class TCAspects {
    private static final DeferredRegister<Aspect> ENTRIES = DeferredRegister.create(
            ResourceLocation.fromNamespaceAndPath(ThaumaContinuum.MOD_ID, "aspects"), ThaumaContinuum.MOD_ID);
    public static final Supplier<IForgeRegistry<Aspect>> REGISTRY = ENTRIES.makeRegistry(RegistryBuilder::new);
    private static final java.util.Map<String, ResourceLocation> BUILT_INS = new java.util.LinkedHashMap<>();
    private record CatalogCache(IForgeRegistry<Aspect> registry,int size,AspectCatalog catalog) {}
    private static CatalogCache cached;
    @net.minecraftforge.eventbus.api.SubscribeEvent public static synchronized void remapped(net.minecraftforge.registries.IdMappingEvent event) { cached=null; }

    private static void registerEntries(net.minecraftforge.registries.RegisterEvent event) {
        if (!event.getRegistryKey().equals(ENTRIES.getRegistryKey())) return;
        for (Aspect definition : AspectDefinitions.bundled().all()) {
            var id=ResourceLocation.parse(definition.tag().contains(":")?definition.tag():"thaumacontinuum:"+definition.tag());
            event.register(ENTRIES.getRegistryKey(), id, () -> definition);
            BUILT_INS.put(definition.tag(), id);
        }
    }

    private TCAspects() {}
    public static void register(IEventBus bus) { ENTRIES.register(bus); bus.addListener(TCAspects::registerEntries); }
    public static Aspect get(LegacyAspect definition) { return REGISTRY.get().getValue(BUILT_INS.get(definition.tag())); }

    /** Runtime snapshot in legacy order, resolved only after registration. */
    public static synchronized AspectCatalog catalog() {
        var registry=REGISTRY.get();int size=registry.getKeys().size();
        if(cached!=null&&cached.registry()==registry&&cached.size()==size)return cached.catalog();
        var ordered=new java.util.LinkedHashMap<String,Aspect>();
        BUILT_INS.forEach((tag,id)->ordered.put(tag,registry.getValue(id)));
        registry.getValues().forEach(value->ordered.putIfAbsent(value.tag(),value));
        var result=new AspectCatalog(ordered.values(),me.zer0m1nd.thaumacont.base.api.data.StartupDefinitions.rules().allowAspectCycles(),me.zer0m1nd.thaumacont.base.api.data.StartupDefinitions.rules().aspectAliases());cached=new CatalogCache(registry,size,result);return result;
    }
}
