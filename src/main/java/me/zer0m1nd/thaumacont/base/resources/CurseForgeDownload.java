package me.zer0m1nd.thaumacont.base.resources;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import me.zer0m1nd.thaumacont.base.download.DownloadQueue;

/** Generic verified upstream archive transport for the core and addon declarations; no challenge scraping. */
public class CurseForgeDownload {
    private static final Set<String> HOSTS = Set.of("www.curseforge.com", "curseforge.com",
            "edge.forgecdn.net", "media.forgecdn.net", "mediafilez.forgecdn.net", "files.forgecdn.net");

    public static URI endpoint(String filePage) throws IOException {
        try {
            var uri = URI.create(filePage);
            if (allowed(uri) && uri.getPath().endsWith(".jar")) return uri;
            if (!"https".equals(uri.getScheme()) || !Set.of("www.curseforge.com", "curseforge.com").contains(uri.getHost())
                    || uri.getPort() != -1 || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
                throw new IllegalArgumentException("Not a CurseForge file page");
            var match = java.util.regex.Pattern.compile("/minecraft/mc-mods/([a-z0-9-]+)/files/([0-9]+)/?").matcher(uri.getPath());
            if (!match.matches()) throw new IllegalArgumentException("A specific CurseForge file is required");
            return URI.create("https://www.curseforge.com/minecraft/mc-mods/" + match.group(1) + "/download/" + match.group(2) + "/file");
        } catch (RuntimeException failure) {
            throw new IOException("Invalid CurseForge download declaration: " + filePage, failure);
        }
    }

    static boolean allowed(URI uri) {
        String host = uri.getHost(), path = uri.getPath();
        if (host == null || path == null || !uri.normalize().equals(uri)) return false;
        boolean githubRelease = host.equals("github.com")
                && path.matches("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/releases/download/[^?#]+\\.jar")
                && uri.getQuery() == null && uri.getFragment() == null;
        boolean githubAssetCdn = Set.of("release-assets.githubusercontent.com", "objects.githubusercontent.com").contains(host);
        boolean mirror = host.equals("mod.mcimirror.top") && (path.matches("/files/[0-9]+/[0-9]+/[^/]+\\.jar")
                || path.matches("/data/[A-Za-z0-9]+/versions/[A-Za-z0-9]+/[^/]+\\.jar"));
        boolean modrinth = host.equals("cdn.modrinth.com") && path.matches("/data/[A-Za-z0-9]+/versions/[A-Za-z0-9]+/[^/]+\\.jar");
        boolean raw = host.equals("raw.githubusercontent.com") && path.matches("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/[0-9a-f]{40}/[^?#]+\\.jar");
        boolean jsdelivr = host.equals("cdn.jsdelivr.net") && path.matches("/gh/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+@[0-9a-f]{40}/[^?#]+\\.jar");
        return "https".equals(uri.getScheme())
                && (HOSTS.contains(host) || githubRelease || githubAssetCdn || mirror || modrinth || raw || jsdelivr)
                && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    /** Try direct CDN sources before mirrors and file download endpoints. */
    static List<URI> attempts(List<String> sources) throws IOException {
        var direct = new LinkedHashSet<URI>();
        var mirrors = new LinkedHashSet<URI>();
        var downloadEndpoints = new LinkedHashSet<URI>();
        for (String source : sources) {
            URI url;
            try { url = endpoint(source); }
            catch (IOException bad) {
                // Browser-only landing pages have no transport attempt.
                continue;
            }
            String host = url.getHost(), raw = url.getRawPath();
            if (host.endsWith(".forgecdn.net") || host.equals("cdn.modrinth.com")) {
                direct.add(url);
                mirrors.add(URI.create("https://mod.mcimirror.top" + raw));
            } else if (host.equals("raw.githubusercontent.com")) {
                direct.add(url);
                var parts = raw.substring(1).split("/", 4);
                mirrors.add(URI.create("https://cdn.jsdelivr.net/gh/" + parts[0] + "/" + parts[1] + "@" + parts[2] + "/" + parts[3]));
            } else if (host.equals("github.com") || host.equals("mod.mcimirror.top") || host.equals("cdn.jsdelivr.net")) {
                direct.add(url);
            } else {
                downloadEndpoints.add(url);
            }
        }
        direct.addAll(mirrors);
        direct.addAll(downloadEndpoints);
        return List.copyOf(direct);
    }

    static boolean webLink(URI uri) {
        return Set.of("https", "http").contains(Objects.toString(uri.getScheme(), "")) && uri.getHost() != null && uri.getUserInfo() == null;
    }

    public static void fetch(URI url, Path file) throws IOException {
        fetch(url, file, (n, total) -> {});
    }

    public static void fetch(URI url, Path file, DownloadQueue.Progress progress) throws IOException {
        if (!allowed(url)) throw new IOException("请在浏览器中打开此地址 / Browser download required");
        transfer(url, file, CurseForgeDownload::allowed, OriginalResources.MAX_JAR_BYTES, 7000, 60000, progress);
    }

    // Separate transport policy enables deterministic local HTTP tests without relaxing production hosts.
    static void transfer(URI url, Path file, Predicate<URI> allowed, long limit, int timeoutMillis, int totalMillis) throws IOException {
        transfer(url, file, allowed, limit, timeoutMillis, totalMillis, (n, total) -> {});
    }

    static void transfer(URI url, Path file, Predicate<URI> allowed, long limit, int timeoutMillis, int totalMillis, DownloadQueue.Progress progress) throws IOException {
        long deadline = System.nanoTime() + totalMillis * 1000000L;
        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!allowed.test(url)) throw new IOException("Download redirect is not a permitted CurseForge HTTPS host: " + url);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Download interrupted");
            long remaining = (deadline - System.nanoTime()) / 1000000L;
            if (remaining <= 0) throw new SocketTimeoutException("Download deadline exceeded");
            var connection = (HttpURLConnection) url.toURL().openConnection();
            int timeout = (int) Math.min(timeoutMillis, Math.max(1, remaining));
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "Thauma-Continuum (legacy resource downloader)");
            connection.setRequestProperty("Accept", "application/java-archive, application/octet-stream;q=0.9");
            try {
                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("Download redirect has no location");
                    try { url = url.resolve(location); } catch (IllegalArgumentException error) { throw new IOException("Invalid download redirect", error); }
                    continue;
                }
                if (code != 200) throw new IOException("CurseForge HTTP " + code + " (" + url.getHost() + ")"
                        + ("challenge".equalsIgnoreCase(connection.getHeaderField("Cf-Mitigated"))
                        ? ": browser verification required; use manual download" : ""));
                if (connection.getContentLengthLong() > limit) throw new IOException("Download exceeds size limit");
                String type = connection.getContentType();
                if (type != null && (type.toLowerCase(Locale.ROOT).contains("text/html") || type.toLowerCase(Locale.ROOT).contains("application/json")))
                    throw new IOException("CurseForge returned a web page instead of a JAR");
                try (var input = connection.getInputStream(); var output = Files.newOutputStream(file)) {
                    byte[] buffer = new byte[16384];
                    long total = 0;
                    while (true) {
                        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Download interrupted");
                        if (System.nanoTime() >= deadline) throw new SocketTimeoutException("Download deadline exceeded");
                        int count = input.read(buffer);
                        if (count == -1) break;
                        total += count;
                        if (total > limit) throw new IOException("Download exceeds size limit");
                        output.write(buffer, 0, count);
                        long before = System.nanoTime();
                        progress.bytes(total, connection.getContentLengthLong());
                        deadline += System.nanoTime() - before;
                    }
                    if (connection.getContentLengthLong() >= 0 && total != connection.getContentLengthLong()) throw new IOException("Incomplete download");
                }
                return;
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many CurseForge download redirects");
    }
}
