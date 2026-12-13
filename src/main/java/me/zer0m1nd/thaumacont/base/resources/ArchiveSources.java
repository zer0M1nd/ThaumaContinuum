package me.zer0m1nd.thaumacont.base.resources;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Expected archive digests keyed by the publisher's URL, including browser-only variants. */
public record ArchiveSources(Map<String,String> hashes, List<String> manualPages) {
    public ArchiveSources {
        hashes = Collections.unmodifiableMap(new LinkedHashMap<>(hashes));
        manualPages = List.copyOf(manualPages);
    }

    static ArchiveSources legacy(String hash, String page, List<String> downloads) {
        var hashes = new LinkedHashMap<String,String>();
        for (String url : downloads) hashes.put(url, hash);
        hashes.putIfAbsent(page, hash);
        return new ArchiveSources(hashes, List.of(page));
    }

    static List<String> read(JsonObject declaration, String field, String fallbackHash, Map<String,String> hashes) throws IOException {
        var urls = new ArrayList<String>();
        if (declaration.has(field)) for (var value : declaration.getAsJsonArray(field)) {
            String url = value.isJsonObject() ? value.getAsJsonObject().get("url").getAsString() : value.getAsString();
            String hash = value.isJsonObject() && value.getAsJsonObject().has("sha256")
                    ? value.getAsJsonObject().get("sha256").getAsString() : fallbackHash;
            if (!hash.matches("[a-fA-F0-9]{64}")) throw new IOException("Invalid SHA-256 for " + url);
            put(hashes, url, hash.toLowerCase(Locale.ROOT));
            urls.add(url);
        }
        return urls;
    }

    private static void put(Map<String,String> hashes, String url, String digest) {
        var prior = hashes.putIfAbsent(url, digest);
        if (prior != null && !prior.equals(digest)) throw new IllegalArgumentException("Conflicting SHA-256 for " + url);
    }

    ArchiveSources merge(ArchiveSources other) {
        var combined = new LinkedHashMap<>(hashes);
        other.hashes.forEach((url, hash) -> put(combined, url, hash));
        var pages = new LinkedHashSet<>(manualPages);
        pages.addAll(other.manualPages);
        return new ArchiveSources(combined, List.copyOf(pages));
    }
}
