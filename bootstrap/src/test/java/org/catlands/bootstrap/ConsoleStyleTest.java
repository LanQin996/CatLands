package org.catlands.bootstrap;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConsoleStyleTest {
    private static final Pattern SGR = Pattern.compile("\033\\[[0-9;]*m");
    private static final String URL = "https://nexus.jsdu.cn/repository/test/1.0/example-1.0.jar";

    @Test void explicitModesWinAndLegacySwitchStillWorks() {
        assertTrue(ConsoleStyle.override("always", "false", Map.of("TERM", "dumb")));
        assertFalse(ConsoleStyle.override("never", "true", Map.of("FORCE_COLOR", "1")));
        assertTrue(ConsoleStyle.override("auto", "true", Map.of()));
        assertFalse(ConsoleStyle.override("auto", "false", Map.of()));
        assertFalse(ConsoleStyle.override("auto", null, Map.of("NO_COLOR", "", "FORCE_COLOR", "1")));
        assertFalse(ConsoleStyle.override("auto", null, Map.of("TERM", "dumb")));
        assertFalse(ConsoleStyle.override("auto", null, Map.of("FORCE_COLOR", "0")));
        assertTrue(ConsoleStyle.override("auto", null, Map.of("FORCE_COLOR", "1")));
        assertNull(ConsoleStyle.override("auto", null, Map.of()));
    }

    @Test void knownEmulatorsAreRecognizedEvenWhenConsoleIsMissing() {
        assertTrue(ConsoleStyle.knownConsole(Map.of("WT_SESSION", "test")));
        assertTrue(ConsoleStyle.knownConsole(Map.of("TERMINAL_EMULATOR", "JetBrains-JediTerm")));
        assertTrue(ConsoleStyle.knownConsole(Map.of("ConEmuANSI", "ON")));
        assertTrue(ConsoleStyle.knownConsole(Map.of("TERM_PROGRAM", "vscode")));
        assertTrue(ConsoleStyle.knownConsole(Map.of("MSYSTEM", "MINGW64", "TERM", "xterm-256color")));
        assertFalse(ConsoleStyle.knownConsole(Map.of()));
    }

    @Test void coloringKeepsLabelsAndUrlsReadableWithoutLeakingToTheNextLine() {
        String plain = render(false);
        String colored = render(true);
        assertFalse(plain.contains("\033"));
        assertEquals(plain, SGR.matcher(colored).replaceAll(""));
        assertTrue(colored.contains(ConsoleStyle.CYAN + URL + ConsoleStyle.RESET));
        assertTrue(colored.contains(ConsoleStyle.PURPLE + "[1/3]"));
        assertTrue(colored.contains(ConsoleStyle.GOLD + "[修复 1/4"));
        assertTrue(colored.contains(ConsoleStyle.BLUE + "[下载 2/4]"));
        assertTrue(colored.contains(ConsoleStyle.GREEN + "100%"));
        assertTrue(colored.contains(ConsoleStyle.RED + "[CatLands]"));
        for (String line : colored.lines().toList()) {
            if (line.indexOf('\033') >= 0) assertEquals(line.lastIndexOf('\033'), line.lastIndexOf(ConsoleStyle.RESET), line);
        }
    }

    private static String render(boolean color) {
        var log = new ByteArrayOutputStream();
        var sink = new PrintStream(log, true, StandardCharsets.UTF_8);
        var ui = new StartupConsole(sink, sink, true, color);
        Path target = Path.of("libraries/test.jar");
        ui.welcome(Path.of("server"));
        ui.checking(target.getParent(), 4);
        ui.plan(4, 4, 4096, 1);
        int id = ui.attempt(target, 1024, URL, 0, 1, 3, true);
        ui.failed(target, "HTTP 503", true);
        ui.attempt(target, 1024, URL, id, 2, 3, true);
        ui.installed(false, 1024);
        for (int i = 2; i <= 4; i++) {
            ui.attempt(target, 1024, URL, 0, 1, 3, false);
            ui.installed(false, 1024);
        }
        ui.wrongJava();
        return log.toString(StandardCharsets.UTF_8);
    }
}
