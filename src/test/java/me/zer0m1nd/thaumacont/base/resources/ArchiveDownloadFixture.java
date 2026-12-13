package me.zer0m1nd.thaumacont.base.resources;

import me.zer0m1nd.thaumacont.base.resources.OriginalResourceDownloads.Result;
import me.zer0m1nd.thaumacont.base.resources.OriginalResourceDownloads.Target;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/** Exercises the production archive task with a fixture transport instead of a rendering client. */
final class ArchiveDownloadFixture {
    @FunctionalInterface
    interface Transfer {
        void fetch(URI source, Path file) throws IOException;
    }

    static List<Result> obtainMissing(
            Path game, List<Target> targets, Consumer<String> progress, Transfer transfer) {
        var results = new ArrayList<Result>();
        for (var target : OriginalResourceDownloads.grouped(targets))
            try {
                var task = new OriginalArchiveTask(game,target);
                Path cache = task.archivePath(target.sha256());
                try (var existing = task.local()) {
                    if (existing != null) {
                        String warning = existing.apply();
                        if (!warning.isEmpty())
                            results.add(new Result(target.owner(), cache, warning, ""));
                        continue;
                    }
                }
                IOException last = null;
                for (URI uri : task.item().links()) {
                    progress.accept(uri.toString());
                    try (var downloaded = task.prepareDownload(uri, file -> transfer.fetch(uri, file))) {
                        results.add(new Result(target.owner(), cache, downloaded.apply(), ""));
                        last = null;
                        break;
                    } catch (IOException failure) {
                        last = failure;
                    }
                }
                if (last != null) throw last;
            } catch (IOException failure) {
                results.add(new Result(target.owner(), null, "", failure.toString()));
            }
        return List.copyOf(results);
    }
}
