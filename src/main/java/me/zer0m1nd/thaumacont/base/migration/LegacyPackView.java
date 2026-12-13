package me.zer0m1nd.thaumacont.base.migration;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;

/** Makes legacy assets and data visible under their new namespaces without editing player packs. */
public final class LegacyPackView implements PackResources {
    private final PackResources source;
    private LegacyPackView(PackResources source) { this.source = source; }

    public static List<PackResources> wrap(List<PackResources> packs, PackType type) {
        return packs.stream().map(p -> {
            if (p instanceof LegacyPackView) return p;
            // A third-party mod can use its own namespace and still contain a legacy data directory.
            if (type == PackType.SERVER_DATA || p.packId().startsWith("file/")) return new LegacyPackView(p);
            for (String name : p.getNamespaces(type)) {
                if (!SeriesNamespaces.current(name).equals(name)) return (PackResources)new LegacyPackView(p);
            }
            return p;
        }).toList();
    }
    @Override public Set<String> getNamespaces(PackType type) {
        var names = new HashSet<String>();
        source.getNamespaces(type).forEach(n -> names.add(SeriesNamespaces.current(n)));
        return names;
    }
    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        var current = source.getResource(type, location);
        String old = SeriesNamespaces.former(location.getNamespace());
        var value = current != null || old == null ? current : source.getResource(type, LegacyLocations.archivePath(old, location.getPath()));
        if (value == null && type == PackType.SERVER_DATA) {
            String previous = directory(location.getPath(), true);
            if (!previous.equals(location.getPath())) {
                value = source.getResource(type, new ResourceLocation(location.getNamespace(), previous));
                if (value == null && old != null) value = source.getResource(type, LegacyLocations.archivePath(old,previous));
            }
        }
        return language(type, location.getPath(), value);
    }
    private static String directory(String path, boolean previous) {
        int slash=path.indexOf('/');
        String head=slash<0?path:path.substring(0,slash);
        String name=previous?SeriesNamespaces.former(head):SeriesNamespaces.current(head);
        return name==null || name.equals(head)?path:name+(slash<0?"":path.substring(slash));
    }
    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput out) {
        String old = SeriesNamespaces.former(namespace);
        String oldPrefix=type==PackType.SERVER_DATA?directory(prefix,true):prefix;
        if (old == null && oldPrefix.equals(prefix) && (type != PackType.SERVER_DATA ||
                !prefix.isEmpty() && directory(prefix,false).equals(prefix))) {
            source.listResources(type, namespace, prefix, (key,value) -> out.accept(key,language(type,key.getPath(),value)));
            return;
        }
        var seen = new HashSet<ResourceLocation>();
        ResourceOutput collect=(key, value) -> {
            String path=type==PackType.SERVER_DATA?directory(key.getPath(),false):key.getPath();
            var canonical = new ResourceLocation(namespace, path);
            if (seen.add(canonical)) out.accept(canonical, language(type,key.getPath(),value));
        };
        source.listResources(type, namespace, prefix, collect);
        if(old!=null) source.listResources(type, old, prefix, collect);
        if(!oldPrefix.equals(prefix)) {
            source.listResources(type,namespace,oldPrefix,collect);
            if(old!=null) source.listResources(type,old,oldPrefix,collect);
        }
    }
    private static IoSupplier<InputStream> language(PackType type,String path,IoSupplier<InputStream> value) {
        if (value == null || type != PackType.CLIENT_RESOURCES || !path.startsWith("lang/") || !path.endsWith(".json")) return value;
        return () -> {
            byte[] original;
            try (var in = value.get()) { original = in.readAllBytes(); }
            try {
                JsonObject text = JsonParser.parseString(new String(original,StandardCharsets.UTF_8)).getAsJsonObject();
                var canonical = new JsonObject();
                boolean changed = false;
                for (var pair : text.entrySet()) {
                    String key = SeriesNamespaces.languageKey(pair.getKey());
                    if (!key.equals(pair.getKey())) {
                        changed = true;
                        if (text.has(key)) continue;
                    }
                    canonical.add(key,pair.getValue());
                }
                if (changed) return new ByteArrayInputStream(canonical.toString().getBytes(StandardCharsets.UTF_8));
            } catch (JsonParseException | IllegalStateException ignored) { /* Vanilla handles malformed language data. */ }
            return new ByteArrayInputStream(original);
        };
    }
    @Override public IoSupplier<InputStream> getRootResource(String... path) { return source.getRootResource(path); }
    @Override public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) throws IOException { return source.getMetadataSection(serializer); }
    @Override public String packId() { return source.packId(); }
    @Override public boolean isBuiltin() { return source.isBuiltin(); }
    @Override public boolean isHidden() { return source.isHidden(); }
    @Override public Collection<PackResources> getChildren() {
        var children = source.getChildren();
        return children == null ? null : children.stream().map(p -> (PackResources)new LegacyPackView(p)).toList();
    }
    @Override public void close() { source.close(); }
}
