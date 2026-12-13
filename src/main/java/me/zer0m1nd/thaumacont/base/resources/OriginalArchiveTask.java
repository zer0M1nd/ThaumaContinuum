package me.zer0m1nd.thaumacont.base.resources;

import me.zer0m1nd.thaumacont.base.download.*;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;

final class OriginalArchiveTask implements DownloadQueue.Task {
    private final Path game, directory;
    private final OriginalResourceDownloads.Target target;
    private final DownloadQueue.Item item;
    private final Map<URI,String> expected = new LinkedHashMap<>();

    OriginalArchiveTask(Path game, OriginalResourceDownloads.Target target) throws IOException {
        this(game, target, true);
    }
    OriginalArchiveTask(Path game, OriginalResourceDownloads.Target target, boolean chinese) throws IOException {
        this.game = game;
        this.directory = OriginalResources.directory(game);
        this.target = target;
        var links = CurseForgeDownload.attempts(target.downloads());
        for (String source : target.downloads()) {
            String hash = target.sources().hashes().getOrDefault(source, target.sha256());
            for (URI link : CurseForgeDownload.attempts(List.of(source))) expected.putIfAbsent(link, hash);
        }
        // An explicit source pin overrides a digest inherited by expanding a mirror alias.
        for (String source : target.downloads()) {
            URI uri = URI.create(source);
            if (expected.containsKey(uri)) expected.put(uri, target.sources().hashes().getOrDefault(source,target.sha256()));
        }
        String id = OriginalResourceDownloads.archiveId(target.legacyModId(), target.minecraftVersion());
        item = new DownloadQueue.Item(id, target.name(),
                target.legacyModId() + " · MC " + target.minecraftVersion(), directory.toString(),
                DownloadQueue.Kind.RESOURCE, links,
                ManualLink.ordered(target.sources().manualPages().stream().map(URI::create).toList(), chinese), null);
    }

    @Override public String skipKey(){return item.kind()+" "+item.id()+" · "+target.sha256();}
    public DownloadQueue.Item item() { return item; }

    public DownloadQueue.Prepared local() throws IOException {
        return local(OriginalResources.archiveHashes(directory));
    }

    DownloadQueue.Prepared local(Map<Path,String> archives) {
        for (var entry : archives.entrySet()) {
            if (!target.accepts(entry.getValue())) continue;
            try {
                var snapshot = target.read(entry.getKey());
                if (target.accepts(snapshot.sha256())) return () -> {
                    if (Files.isDirectory(directory.resolve(item.id()), LinkOption.NOFOLLOW_LINKS)
                            && !snapshot.sha256().equals(OriginalResources.archiveHash(snapshot.file())))
                        throw new IOException("Original JAR changed: " + snapshot.file());
                    return finish(snapshot);
                };
            } catch (IOException ignored) {}
        }
        return null;
    }

    public DownloadQueue.Prepared dropped(DownloadQueue.DroppedFile file) throws IOException {
        if (!target.accepts(file.sha256())) return null;
        return stage(file.sha256(), temp -> Files.copy(file.path(), temp, StandardCopyOption.REPLACE_EXISTING));
    }

    public DownloadQueue.Prepared download(URI uri, DownloadQueue.Progress progress) throws IOException {
        return prepareDownload(uri, file -> CurseForgeDownload.fetch(uri, file, progress));
    }

    @FunctionalInterface
    interface Fetch { void write(Path temporary) throws IOException; }

    DownloadQueue.Prepared prepareDownload(URI uri, Fetch fetch) throws IOException {
        String hash = expected.get(uri);
        if (hash == null) throw new IOException("No SHA-256 declared for this source");
        return stage(hash, fetch);
    }

    private DownloadQueue.Prepared stage(String expectedHash, Fetch fetch) throws IOException {
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, ".thaumacont-download-", ".part");
        try {
            fetch.write(temporary);
            var snapshot = target.read(temporary);
            if (!expectedHash.equals(snapshot.sha256())) throw new IOException("SHA-256 mismatch · " + target.name());
            return new DownloadQueue.Prepared() {
                public String apply() throws IOException {
                    Path archive = archivePath(snapshot.sha256());
                    if (!expectedHash.equals(OriginalResources.archiveHash(temporary))) throw new IOException("Staged JAR changed: " + target.name());
                    try {
                        Files.move(temporary, archive, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException unsupported) {
                        Files.move(temporary, archive, StandardCopyOption.REPLACE_EXISTING);
                    }
                    return finish(snapshot);
                }
                public void close() throws IOException { Files.deleteIfExists(temporary); }
            };
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temporary);
            throw e;
        }
    }

    Path archivePath(String hash) {
        return directory.resolve(item.id() + "-" + hash + ".jar");
    }

    private String finish(OriginalResources.Snapshot snapshot) {
        LegacyResourceCleanup.replaced(game, item.id(), snapshot);
        return "";
    }
}
