package org.catlands.bootstrap;

import java.io.File;
import java.io.InputStream;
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
        // Compile the bootstrap for Java 8 so old launchers get an actionable diagnostic.
        if (!"25".equals(System.getProperty("java.specification.version"))) {
            System.err.println("CatLands requires Java 25. Current Java: " + System.getProperty("java.version")
                    + " (" + System.getProperty("java.home") + ")");
            System.exit(1);
            return;
        }
        System.out.println("[CatLands] " + Main.class.getPackage().getImplementationVersion()
                + " | Minecraft 1.12.2 | Checking server libraries");
        Path libraries = Paths.get("libraries").toAbsolutePath().normalize();
        List<Path> files;
        try (InputStream manifest = Main.class.getResourceAsStream("/catlands/libraries.tsv")) {
            files = LibraryInstaller.install(libraries, manifest, LibraryInstaller::open);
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
