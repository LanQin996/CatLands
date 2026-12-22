package org.catlands.bootstrap;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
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
    void corruptCacheAndWrongMirrorPayloadAreRepairedFromTheOrigin() throws Exception {
        String entry = row("server.jar", "game", "https://mirror.invalid/mc.jar\thttps://official.invalid/mc.jar");
        Files.writeString(libraries.resolve("server.jar"), "oops");
        List<String> attempts = new ArrayList<>();
        LibraryInstaller.install(libraries, bytes(entry), source -> {
            attempts.add(source);
            return bytes(source.contains("mirror") ? "junk" : "game");
        });
        assertEquals(List.of("https://mirror.invalid/mc.jar", "https://official.invalid/mc.jar"), attempts);
        assertEquals("game", Files.readString(libraries.resolve("server.jar")));
    }

    @Test
    void failedTransferNeverPublishesPartialFilesOrClobbersExistingData() throws Exception {
        String entry = row("runtime.jar", "good", "https://mirror.invalid/runtime.jar");
        Path existing = Files.writeString(libraries.resolve("runtime.jar"), "old");
        AtomicInteger attempts = new AtomicInteger();
        IOException failure = assertThrows(IOException.class, () ->
                LibraryInstaller.install(libraries, bytes(entry), source -> {
                    int n = attempts.incrementAndGet();
                    if (n == 1) throw new IOException("unavailable");
                    return bytes(n == 2 ? "ab" : "longer than allowed");
                }));
        assertTrue(failure.getMessage().contains("runtime.jar"));
        assertEquals(3, attempts.get());
        assertEquals("old", Files.readString(existing));
        try (var files = Files.list(libraries)) {
            assertEquals(List.of(existing), files.toList());
        }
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
