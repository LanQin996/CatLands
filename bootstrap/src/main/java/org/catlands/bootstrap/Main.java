package org.catlands.bootstrap;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.StringJoiner;

/** A JDK-only bootstrap; no game or dependency classes may be resolved before installation. */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Throwable {
        boolean colors = ConsoleStyle.initialize();
        // Preserve the active terminal code page. Windows pipes (IDE or server panel) usually
        // expect UTF-8, but JDK 25 otherwise inherits the system ANSI code page for PrintStream.
        if (System.console() == null && System.getProperty("os.name").startsWith("Windows")
                && !Boolean.getBoolean("catlands.nativeEncoding")) {
            System.setOut(new PrintStream(System.out, true, "UTF-8"));
            System.setErr(new PrintStream(System.err, true, "UTF-8"));
            // A JLine dumb terminal may bypass PrintStream and write straight to the descriptors.
            System.getProperties().putIfAbsent("org.jline.terminal.stdout.encoding", "UTF-8");
            System.getProperties().putIfAbsent("org.jline.terminal.stderr.encoding", "UTF-8");
        }
        StartupConsole console = new StartupConsole();
        // Compile the bootstrap for Java 8 so old launchers get an actionable diagnostic.
        if (!"25".equals(System.getProperty("java.specification.version"))) {
            console.wrongJava();
            System.exit(1);
            return;
        }
        Path libraries = Paths.get("libraries").toAbsolutePath().normalize();
        List<Path> files;
        // Only change output modes until JLine takes over. Never create a second keyboard reader.
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        try (AutoCloseable output = windows && colors && System.console() != null ? new WindowsConsole() : null) {
            console.welcome(libraries.getParent());
            try (InputStream manifest = Main.class.getResourceAsStream("/catlands/libraries.tsv")) {
                files = LibraryInstaller.install(libraries, manifest, LibraryInstaller::open, console);
                console.complete();
            } catch (IOException e) {
                console.abort(e);
                files = null;
            }
        }
        if (files == null) {
            System.exit(1);
            return;
        }
        // Keep Foundation's generated overlay and its marker under the same validated root.
        System.setProperty("outlands.install.dir", libraries.toRealPath().toString());
        System.setProperty("outlands.install.verify", "deep");
        launch(files, args);
    }

    static void launch(List<Path> files, String[] args) throws Throwable {
        // Foundation reads java.class.path to locate both the vanilla server and the binary
        // patch pack. It runs on a separate thread; keep the game loader alive for its lifetime.
        // No JVM relaunch: the host's heap, GC flags, standard streams and exit status survive.
        URL[] urls = new URL[files.size()];
        StringJoiner classpath = new StringJoiner(File.pathSeparator);
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            urls[i] = file.toUri().toURL();
            classpath.add(file.toString());
        }
        System.setProperty("java.class.path", classpath.toString());
        if (System.getProperty("log4j.configurationFile") == null) {
            System.setProperty("log4j.configurationFile", "log4j2_server.xml");
        }
        URLClassLoader game = new URLClassLoader(urls, Main.class.getClassLoader());
        Thread.currentThread().setContextClassLoader(game);
        String[] launchArgs = new String[args.length + 2];
        launchArgs[0] = "--tweakClass";
        launchArgs[1] = "net.minecraftforge.fml.common.launcher.FMLServerTweaker";
        System.arraycopy(args, 0, launchArgs, 2, args.length);
        Class<?> foundation = Class.forName("top.outlands.foundation.boot.Foundation", true, game);
        try {
            foundation.getMethod("main", String[].class).invoke(null, (Object) launchArgs);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
