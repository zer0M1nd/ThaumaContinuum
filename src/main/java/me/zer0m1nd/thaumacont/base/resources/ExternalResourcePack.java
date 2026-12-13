package me.zer0m1nd.thaumacont.base.resources;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;

/** Exposes only conversion outputs, never unrelated or stale files in the cache. */
public class ExternalResourcePack extends PathPackResources {
    private final Set<String> allowed;
    private final Set<ResourceLocation> allowedLocations;
    private final Set<String> namespaces;

    public ExternalResourcePack(String id, Path root, Set<String> allowed) {
        super(id, root, true);
        this.allowed = Set.copyOf(allowed);
        var locs = new HashSet<ResourceLocation>(allowed.size() * 2);
        var ns = new HashSet<String>();
        for (String entry : this.allowed) {
            if (!entry.startsWith("assets/")) continue;
            int secondSlash = entry.indexOf('/', 7);
            if (secondSlash <= 7 || secondSlash + 1 >= entry.length()) continue;
            String namespace = entry.substring(7, secondSlash);
            ns.add(namespace);
            var parsed = ResourceLocation.tryParse(namespace + ":" + entry.substring(secondSlash + 1));
            if (parsed != null) locs.add(parsed);
        }
        this.allowedLocations = Set.copyOf(locs);
        this.namespaces = Set.copyOf(ns);
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) {
        return allowed.contains(String.join("/", path)) ? super.getRootResource(path) : null;
    }

    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        return type == PackType.CLIENT_RESOURCES && allowedLocations.contains(location)
                ? super.getResource(type, location) : null;
    }

    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !namespaces.contains(namespace)) return;
        String base = "assets/" + namespace + "/";
        String directory = prefix.isEmpty() ? base : base + prefix + "/";
        allowed.stream().filter(path -> path.startsWith(directory)).sorted().forEach(path -> {
            var location = ResourceLocation.tryParse(namespace + ":" + path.substring(base.length()));
            // Like vanilla packs, ignore invalid entries instead of crashing the entire atlas reload.
            if (location == null) return;
            var resource = getResource(type, location);
            if (resource != null) output.accept(location, resource);
        });
    }

    @Override public Set<String> getNamespaces(PackType type) {
        return type != PackType.CLIENT_RESOURCES ? Set.of() : namespaces;
    }
}
