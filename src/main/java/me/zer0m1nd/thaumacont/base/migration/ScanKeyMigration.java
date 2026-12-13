package me.zer0m1nd.thaumacont.base.migration;

import java.util.concurrent.ConcurrentHashMap;

/** Old knowledge files contain only a decimal hash. Calculate both hashes from the actual scan rule. */
public final class ScanKeyMigration {
    private static final ConcurrentHashMap<String, String> FORMER = new ConcurrentHashMap<>();

    private ScanKeyMigration() {}

    public static int registryHash(String id, String suffix) {
        int currentHash = (id + suffix).hashCode();
        int colon = id.indexOf(':');
        String former = colon < 0 ? null : SeriesNamespaces.former(id.substring(0, colon));
        // NBT identity contains the matched rule predicates, never arbitrary per-stack NBT.
        String formerSuffix = suffix.startsWith(":nbt:") ? SeriesNamespaces.formerReference(suffix) : suffix;
        if (former == null && suffix.equals(formerSuffix)) return currentHash;
        String formerId = former == null ? id : former + id.substring(colon);
        String oldHash = Integer.toString((formerId + formerSuffix).hashCode());
        String current = Integer.toString(currentHash);
        if (!current.equals(oldHash)) {
            // A collision between two observed rewrites must never grant the other scan.
            FORMER.merge(current, oldHash, (a, b) -> a.equals(b) ? a : "");
        }
        return currentHash;
    }

    public static String formerHash(String current) {
        String former = FORMER.get(current);
        return former == null || former.isEmpty() ? null : former;
    }
}
