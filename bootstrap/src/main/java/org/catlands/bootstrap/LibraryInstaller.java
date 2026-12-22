package org.catlands.bootstrap;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Resolves the classpath in manifest order even when downloads finish out of order. */
final class LibraryInstaller {
    static final String EMBEDDED = "embedded:outlands.jar";
    private static final int ATTEMPTS = 3;

    interface Source {
        InputStream open(String location) throws IOException;
    }

    private final Path target;
    private final long size;
    private final String hash;
    private final List<String> sources;

    private LibraryInstaller(Path directory, String line) throws IOException {
        String[] row = line.split("\t", -1);
        if (row.length < 4 || !row[0].matches("[a-f0-9]{64}") || !row[1].matches("[1-9][0-9]{0,15}")) {
            throw new IOException("Invalid CatLands library record: " + line);
        }
        hash = row[0];
        size = Long.parseLong(row[1]);
        // Maven paths use '/' on all platforms. Reject drives, backslashes, empty segments,
        // traversal and NTFS alternate data streams before handing the name to the OS.
        if (!row[2].matches("(?:[A-Za-z0-9_-][A-Za-z0-9_.+-]*/)*[A-Za-z0-9_-][A-Za-z0-9_.+-]*[.]jar")) {
            throw new IOException("Invalid library path: " + row[2]);
        }
        target = directory.resolve(row[2]);
        sources = Arrays.asList(row).subList(3, row.length);
        for (String source : sources) {
            if (!EMBEDDED.equals(source) && !source.startsWith("https://")) {
                throw new IOException("Invalid library source: " + source);
            }
        }
    }

    static List<Path> install(Path directory, InputStream manifest, Source source) throws IOException, InterruptedException {
        return install(directory, manifest, source, new StartupConsole());
    }

    static List<Path> install(Path directory, InputStream manifest, Source source, StartupConsole console)
            throws IOException, InterruptedException {
        if (manifest == null) throw new IOException("Missing CatLands library manifest");
        Path absolute = directory.toAbsolutePath().normalize();
        Path root = absolute.getParent().toRealPath().resolve(absolute.getFileName());
        List<LibraryInstaller> libraries = new ArrayList<>();
        Set<Path> paths = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(manifest, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                LibraryInstaller library = new LibraryInstaller(root, line);
                if (!paths.add(library.target)) throw new IOException("Duplicate library: " + library.target);
                libraries.add(library);
            }
        }
        if (libraries.isEmpty()) throw new IOException("Empty CatLands library manifest");

        // Validate before publishing anything. Do not traverse symlinks or Windows junctions
        // while creating a missing subtree under libraries/.
        console.checking(root, libraries.size());
        Set<Path> checked = new HashSet<>();
        checkDirectory(root);
        checked.add(root);
        for (LibraryInstaller library : libraries) {
            Path target = library.target;
            Path dir = root;
            for (Path segment : root.relativize(target.getParent())) {
                dir = dir.resolve(segment);
                if (checked.add(dir)) checkDirectory(dir);
            }
            checkTarget(target);
            if (library.sources.contains(EMBEDDED)) {
                // Foundation creates the server overlay and its marker next to the loader.
                try (java.nio.file.DirectoryStream<Path> entries = Files.newDirectoryStream(dir, "*-mc-server-patched.jar*")) {
                    for (Path entry : entries) checkTarget(entry);
                }
            }
        }

        ExecutorService pool = Executors.newFixedThreadPool(5);
        try {
            // Measure cache hits before downloading. The queue and progress totals reflect actual work.
            List<Future<Boolean>> checks = new ArrayList<>();
            for (LibraryInstaller library : libraries) checks.add(pool.submit(library::cached));
            List<Path> classpath = new ArrayList<>();
            List<LibraryInstaller> pending = new ArrayList<>();
            int downloads = 0, repairs = 0;
            long downloadBytes = 0;
            for (int i = 0; i < libraries.size(); i++) {
                LibraryInstaller library = libraries.get(i);
                classpath.add(library.target);
                if (checks.get(i).get()) continue;
                pending.add(library);
                if (Files.exists(library.target)) repairs++;
                if (!EMBEDDED.equals(library.sources.get(0))) {
                    downloads++;
                    downloadBytes += library.size;
                }
            }
            console.plan(pending.size(), downloads, downloadBytes, repairs);
            List<Future<?>> transfers = new ArrayList<>();
            for (LibraryInstaller library : pending) {
                transfers.add(pool.submit(() -> {
                    library.prepare(source, console);
                    return null;
                }));
            }
            for (Future<?> transfer : transfers) transfer.get();
            return classpath;
        } catch (ExecutionException e) {
            throw new IOException("CatLands installation failed: " + e.getCause().getMessage(), e.getCause());
        } finally {
            pool.shutdownNow();
            // Let interrupted workers remove their .part files before the launcher exits on failure.
            pool.awaitTermination(35, TimeUnit.SECONDS);
        }
    }

    private static void checkTarget(Path target) throws IOException {
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                && (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || !target.toRealPath().equals(target))) {
            throw new IOException("Unsafe library target: " + target);
        }
    }

    private static void checkDirectory(Path path) throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(path);
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path)) {
            throw new IOException("Unsafe library directory: " + path);
        }
    }

    private boolean cached() throws IOException, InterruptedException {
        if (!Files.isRegularFile(target) || Files.size(target) != size) return false;
        try (InputStream cached = Files.newInputStream(target)) {
            return verified(cached, null, null);
        }
    }

    private void prepare(Source source, StartupConsole console) throws IOException, InterruptedException {
        IOException failure = new IOException("Could not install " + target);
        boolean repair = Files.exists(target);
        int number = 0;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            if (attempt > 0) Thread.sleep(500L * attempt);
            String location = sources.get(attempt % sources.size());
            Path temporary = Files.createTempFile(target.getParent(), ".catlands-", ".part");
            try {
                number = console.attempt(target, size, location, number, attempt + 1, ATTEMPTS, repair);
                try (InputStream input = source.open(location); OutputStream output = Files.newOutputStream(temporary)) {
                    if (!verified(input, output, EMBEDDED.equals(location) ? null : console)) {
                        throw new IOException("Invalid size or SHA-256");
                    }
                }
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
                console.installed(EMBEDDED.equals(location), size);
                return;
            } catch (IOException e) {
                failure.addSuppressed(e);
                console.failed(target, e.getMessage(), !EMBEDDED.equals(location) && attempt + 1 < ATTEMPTS);
                if (EMBEDDED.equals(location)) break;
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        throw failure;
    }

    private boolean verified(InputStream input, OutputStream output, StartupConsole progress) throws IOException, InterruptedException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        long total = 0;
        byte[] buffer = new byte[65536];
        for (int count; (count = input.read(buffer)) != -1;) {
            if (Thread.interrupted()) throw new InterruptedException();
            total += count;
            if (total > size) return false;
            digest.update(buffer, 0, count);
            if (output != null) output.write(buffer, 0, count);
            if (progress != null) progress.receiving(target, total, size);
        }
        return total == size && new java.math.BigInteger(1, digest.digest()).equals(new java.math.BigInteger(hash, 16));
    }

    static InputStream open(String location) throws IOException {
        if (EMBEDDED.equals(location)) {
            InputStream input = LibraryInstaller.class.getResourceAsStream("/catlands/outlands.jar");
            if (input == null) throw new IOException("The embedded Outlands runtime is missing");
            return input;
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(location).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "CatLands/1.12.2");
        int status = connection.getResponseCode();
        if (status != HttpURLConnection.HTTP_OK) {
            connection.disconnect();
            throw new IOException("HTTP " + status);
        }
        return connection.getInputStream();
    }
}
