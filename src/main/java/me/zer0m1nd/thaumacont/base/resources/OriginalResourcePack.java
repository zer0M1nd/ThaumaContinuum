package me.zer0m1nd.thaumacont.base.resources;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/** One reload's verified JAR bytes and derived resources, exposed only under their mapped names. */
final class OriginalResourcePack extends AbstractPackResources {
    private final byte[] metadata;
    private final Map<ResourceLocation, byte[]> entries;
    private final Set<String> namespaces;

    OriginalResourcePack(String id, Map<String, byte[]> output) {
        super(id, true);
        metadata = Objects.requireNonNull(output.get("pack.mcmeta"));
        var indexed = new TreeMap<ResourceLocation, byte[]>();
        var domains = new HashSet<String>();
        output.forEach((path, bytes) -> {
            if (!path.startsWith("assets/")) return;
            var parts = path.split("/", 3);
            if (parts.length != 3) return;
            var location = ResourceLocation.tryParse(parts[1] + ":" + parts[2]);
            if (location != null) {
                domains.add(parts[1]);
                indexed.put(location, Objects.requireNonNull(bytes, path));
            }
        });
        entries = Collections.unmodifiableMap(indexed);
        namespaces = Set.copyOf(domains);
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) {
        String key = String.join("/",path);
        if ("pack.mcmeta".equals(key)) return () -> new ByteArrayInputStream(metadata);
        if (!OriginalResources.safePath(key)) return null;
        var parts = key.split("/",3);
        if (parts.length != 3) return null;
        var location = ResourceLocation.tryParse(parts[1] + ":" + parts[2]);
        return location == null ? null : getResource(PackType.CLIENT_RESOURCES,location);
    }
    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        byte[] bytes = type == PackType.CLIENT_RESOURCES ? entries.get(location) : null;
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }
    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !namespaces.contains(namespace)) return;
        String directory = prefix.isEmpty() ? "" : prefix + "/";
        entries.forEach((location, bytes) -> {
            if (location.getNamespace().equals(namespace) && location.getPath().startsWith(directory))
                output.accept(location, () -> new ByteArrayInputStream(bytes));
        });
    }
    @Override public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? namespaces : Set.of();
    }
    @Override public void close() {}
}
