package me.zer0m1nd.thaumacont.base.migration;

import java.util.*;
import net.minecraftforge.fml.*;
import net.minecraftforge.fml.loading.FMLLoader;

/** Resolve legacy FML queries to the actual installed container. Enumeration and saved mod lists stay canonical. */
public final class LegacyModLookups implements IModStateProvider {
    @Override public List<IModLoadingState> getAllStates() {
        return List.of(ModLoadingState.withInline("CONTINUUM_LEGACY_LOOKUPS","",ModLoadingPhase.GATHER,LegacyModLookups::install));
    }
    public static synchronized void install(ModList mods) {
        alias(mods,"fileById");
        alias(mods,"indexedMods");
        alias(FMLLoader.getLoadingModList(),"fileById");
    }
    private static void alias(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            @SuppressWarnings("unchecked") var index = (Map<String,Object>) field.get(owner);
            if (index != null && !(index instanceof Lookup<?>)) field.set(owner,new Lookup<>(index));
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot read Forge 47 mod index " + name,e); }
    }
    private static final class Lookup<T> extends AbstractMap<String,T> {
        private final Map<String,T> entries;
        Lookup(Map<String,T> entries) { this.entries = entries; }
        @Override public Set<Entry<String,T>> entrySet() { return entries.entrySet(); }
        @Override public T get(Object key) {
            T direct = entries.get(key);
            if (direct != null || !(key instanceof String id)) return direct;
            return entries.get(SeriesNamespaces.current(id));
        }
        @Override public boolean containsKey(Object key) { return get(key) != null; }
    }
}
