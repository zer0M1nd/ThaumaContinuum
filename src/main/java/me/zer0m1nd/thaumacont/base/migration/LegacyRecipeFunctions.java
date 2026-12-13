package me.zer0m1nd.thaumacont.base.migration;

import java.util.AbstractMap;
import java.util.Map;
import java.util.Set;

/** KubeJS exposes both plain namespace keys and qualified recipe functions in one mutable map. */
public final class LegacyRecipeFunctions<V> extends AbstractMap<String,V> {
    private final Map<String,V> entries;
    public LegacyRecipeFunctions(Map<String,V> entries) { this.entries=entries; }

    private Object resolve(Object key) {
        if (!(key instanceof String id) || entries.containsKey(id)) return key;
        int colon=id.indexOf(':');
        if (colon<0) return SeriesNamespaces.current(id);
        String ns=id.substring(0,colon), now=SeriesNamespaces.current(ns);
        return ns.equals(now) ? id : now+id.substring(colon);
    }
    @Override public Set<Entry<String,V>> entrySet() { return entries.entrySet(); }
    @Override public V get(Object key) { return entries.get(resolve(key)); }
    @Override public boolean containsKey(Object key) { return entries.containsKey(resolve(key)); }
    @Override public V put(String key,V value) { return entries.put((String)resolve(key),value); }
    @Override public V remove(Object key) { return entries.remove(resolve(key)); }
    @Override public void clear() { entries.clear(); }
}
