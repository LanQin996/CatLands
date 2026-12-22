package org.catlands.bootstrap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class LibraryInstallerTest {
    @TempDir Path libraries;

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();

    private StartupConsole console(boolean chinese) {
        var stream = new PrintStream(output, true, StandardCharsets.UTF_8);
        return new StartupConsole(stream, stream, chinese, false);
    }

    private String log() {
        return output.toString(StandardCharsets.UTF_8);
    }

    private static InputStream bytes(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String row(String path, String data, String urls) throws Exception {
        byte[] payload = data.getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
        return hash + "\t" + payload.length + "\t" + path + "\t" + urls + "\n";
    }

    @Test
    void installationPreservesOrderAndCacheDoesNotNeedNetwork() throws Exception {
        String entries = row("org/example/loader.jar", "loader", "embedded:outlands.jar")
                + row("library.jar", "dep", "https://mirror.invalid/library.jar")
                + row("minecraft-1.12.2-server.jar", "game", "https://official.invalid/server.jar");
        List<Path> installed = LibraryInstaller.install(libraries, bytes(entries), source -> bytes(
                source.startsWith("embedded:") ? "loader" : source.contains("mirror") ? "dep" : "game"));
        assertEquals(List.of(libraries.resolve("org/example/loader.jar"), libraries.resolve("library.jar"),
                libraries.resolve("minecraft-1.12.2-server.jar")), installed);
        assertEquals(installed, LibraryInstaller.install(libraries, bytes(entries), source -> fail("cache miss: " + source)));
        assertFalse(Files.exists(libraries.resolve("eula.txt")));
    }

    @Test
    void printsActualUrlsBeforeOpeningThemAndOnlySummarizesCacheHits() throws Exception {
        String link = "https://nexus.jsdu.cn/repository/example/dep/1/dep-1.jar";
        String server = "https://piston-data.mojang.com/v1/objects/example/server.jar";
        String entries = row("runtime/loader.jar", "loader", "embedded:outlands.jar")
                + row("lib/dep-1.jar", "dep", link) + row("mc.jar", "game", server);
        StartupConsole ui = console(true);
        LibraryInstaller.install(libraries, bytes(entries), source -> {
            if (source.equals(LibraryInstaller.EMBEDDED)) return bytes("loader");
            assertTrue(log().lines().anyMatch(line -> line.endsWith("  " + source)), log());
            return bytes(source.equals(link) ? "dep" : "game");
        }, ui);
        ui.complete();
        String cold = log();
        assertTrue(cold.contains("待下载 2 (7 B)"));
        assertTrue(cold.contains("[解包] loader.jar"));
        assertTrue(cold.contains("mc.jar") && cold.contains(server));
        assertEquals(2, cold.lines().filter(line -> line.contains("https://")).count());
        assertTrue(cold.indexOf("[下载 1/2]") < cold.indexOf("[下载 2/2]"));
        assertTrue(cold.contains("100%") && cold.contains("3/3"));
        assertFalse(cold.contains("embedded:"));
        assertFalse(cold.contains("\033["));

        output.reset();
        ui = console(true);
        LibraryInstaller.install(libraries, bytes(entries), source -> fail("unexpected network"), ui);
        ui.complete();
        assertTrue(log().contains("3/3 项缓存校验通过，无需下载"));
        assertFalse(log().contains("https://"));
        assertFalse(log().contains("[解包]"));
    }

    @Test
    void everyConcurrentTransferHasAnIntactLinkAndUniqueNumber() throws Exception {
        var manifest = new StringBuilder();
        for (int i = 1; i <= 32; i++) {
            manifest.append(row(i + ".jar", "data", "https://example.invalid/" + i + ".jar"));
        }
        LibraryInstaller.install(libraries, bytes(manifest.toString()), source -> bytes("data"), console(false));
        List<String> requests = log().lines().filter(line -> line.contains("[Download ")).toList();
        assertEquals(32, requests.size());
        for (int i = 1; i <= 32; i++) {
            assertTrue(requests.get(i - 1).startsWith("[CatLands] [Download " + i + "/32] "));
            String url = "https://example.invalid/" + i + ".jar";
            assertEquals(1, requests.stream().filter(line -> line.endsWith(url)).count());
        }
        assertEquals(1, log().lines().filter(line -> line.contains("100%")).count());
    }

    @Test
    void corruptCacheAndWrongMirrorPayloadAreRepairedFromTheOrigin() throws Exception {
        String entry = row("server.jar", "game", "https://mirror.invalid/mc.jar\thttps://official.invalid/mc.jar");
        Files.writeString(libraries.resolve("server.jar"), "oops");
        List<String> attempts = new ArrayList<>();
        StartupConsole ui = console(true);
        LibraryInstaller.install(libraries, bytes(entry), source -> {
            attempts.add(source);
            return bytes(source.contains("mirror") ? "junk" : "game");
        }, ui);
        ui.complete();
        assertTrue(log().contains("[修复 1/1]"));
        assertTrue(log().contains("重试 2/3"));
        assertTrue(log().indexOf("https://mirror.invalid/") < log().indexOf("https://official.invalid/"));
        assertEquals(1, log().lines().filter(line -> line.contains("100%")).count());
        assertEquals(List.of("https://mirror.invalid/mc.jar", "https://official.invalid/mc.jar"), attempts);
        assertEquals("game", Files.readString(libraries.resolve("server.jar")));
    }

    @Test
    void failedTransferNeverPublishesPartialFilesOrClobbersExistingData() throws Exception {
        String entry = row("runtime.jar", "good", "https://mirror.invalid/runtime.jar");
        Path existing = Files.writeString(libraries.resolve("runtime.jar"), "old");
        AtomicInteger attempts = new AtomicInteger();
        StartupConsole ui = console(false);
        IOException failure = assertThrows(IOException.class, () ->
                LibraryInstaller.install(libraries, bytes(entry), source -> {
                    int n = attempts.incrementAndGet();
                    if (n == 1) throw new IOException("unavailable");
                    return bytes(n == 2 ? "ab" : "longer than allowed");
                }, ui));
        ui.abort(failure);
        assertTrue(log().contains("Startup stopped:") && log().contains("runtime.jar"));
        assertFalse(log().contains("100%") || log().contains("[3/3]"));
        assertEquals(3, log().lines().filter(line -> line.endsWith("https://mirror.invalid/runtime.jar")).count());
        assertTrue(failure.getMessage().contains("runtime.jar"));
        assertEquals(3, attempts.get());
        assertEquals("old", Files.readString(existing));
        try (var files = Files.list(libraries)) {
            assertEquals(List.of(existing), files.toList());
        }
    }

    @Test
    void bannerAndFileSizeAreReadableInPlainLogs() {
        var ui = console(true);
        ui.welcome(libraries);
        assertTrue(log().contains("CatLands"));
        assertTrue(log().contains("Minecraft 1.12.2"));
        assertTrue(log().contains("Java " + System.getProperty("java.version")));
        assertTrue(log().contains(libraries.toString()));
        assertFalse(log().contains("\033["));
        assertEquals("1.5 KiB", StartupConsole.size(1536));
        assertEquals("1.0 MiB", StartupConsole.size(1024 * 1024));
        assertEquals("6.0 GiB", StartupConsole.size(6L * 1024 * 1024 * 1024));
    }

    @Test
    void rejectsBrokenOrUnsafeManifestsBeforeFetchingAnything() throws Exception {
        String valid = row("file.jar", "test", "https://example.invalid/file.jar");
        for (String input : List.of("", "bad record", valid + valid, valid.replace("file.jar", "../outside.jar"),
                valid.replace("file.jar", "lib/../file.jar"), valid.replace("file.jar", "lib\\outside.jar"),
                valid.replace("file.jar", "C:/outside.jar"), valid.replace("file.jar", "/outside.jar"),
                valid.replace("file.jar", "x:stream.jar"), valid.replace("https:", "http:"))) {
            assertThrows(IOException.class, () -> LibraryInstaller.install(libraries, bytes(input),
                    source -> fail("should not fetch " + source)));
        }
    }

    @Test
    void rejectsDirectoriesInPlaceOfLibrariesBeforeFetchingAnything() throws Exception {
        Files.createDirectory(libraries.resolve("dependency.jar"));
        String manifest = row("dependency.jar", "test", "https://example.invalid/library.jar");
        assertThrows(IOException.class, () -> LibraryInstaller.install(libraries, bytes(manifest),
                source -> fail("should not fetch " + source)));
    }
}
