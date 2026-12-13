package me.zer0m1nd.thaumacont.base.migration;

import java.io.*;
import java.nio.file.*;

/** Adopt existing global and default world configuration before Forge opens the new config specs. */
public final class InstanceNamespaces {
    private InstanceNamespaces() {}

    public static void migrate(Path game) {
        try {
            migrateKeyBindings(game.resolve("options.txt"));
            for (String child : new String[]{"config", "defaultconfigs"}) {
                Path dir = game.resolve(child);
                if (!Files.isDirectory(dir)) continue;
                try (var files = Files.list(dir)) {
                    for (Path source : files.toList()) {
                        String name = source.getFileName().toString();
                        String current = SeriesNamespaces.filename(name);
                        if (name.equals(current)) continue;
                        Path target = dir.resolve(current);
                        if (Files.isSymbolicLink(source) || Files.isSymbolicLink(target))
                            throw new IOException("Linked configuration path: " + source);
                        if (Files.exists(target)) {
                            if (Files.isRegularFile(source) && Files.isRegularFile(target) && Files.mismatch(source, target) == -1) continue;
                            throw new IOException("Conflicting configurations: " + source + " / " + target);
                        }
                        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
                    }
                }
            }
        } catch (IOException e) { throw new UncheckedIOException("Cannot safely migrate existing configurations", e); }
    }

    static void migrateKeyBindings(Path options) throws IOException {
        if (!Files.isRegularFile(options, LinkOption.NOFOLLOW_LINKS)) return;
        String previous = Files.readString(options);
        var entries = java.util.regex.Pattern.compile("(?m)^key_([^:\\r\\n]+)(:[^\\r\\n]*)").matcher(previous);
        var existing = new java.util.HashSet<String>();
        while (entries.find()) existing.add(entries.group(1));
        entries.reset();
        String converted = entries.replaceAll(match -> {
            String old = match.group(1), current = SeriesNamespaces.languageKey(old);
            String replacement = existing.contains(current) ? match.group() : "key_" + current + match.group(2);
            return java.util.regex.Matcher.quoteReplacement(replacement);
        });
        if (previous.equals(converted)) return;
        Path temp = Files.createTempFile(options.getParent(), "tc-key-bindings-", ".tmp");
        try {
            Files.writeString(temp, converted);
            Files.move(temp, options, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
