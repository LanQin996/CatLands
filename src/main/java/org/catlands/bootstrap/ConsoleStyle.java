package org.catlands.bootstrap;

import java.lang.management.ManagementFactory;
import java.util.Map;

/** Shared by the standalone launcher and the game class loader. Keep this source Java 8 compatible. */
public final class ConsoleStyle {
    // The terminal owns the actual RGB values. Standard bright colors also work on 16-color consoles.
    public static final String BRAND = "\033[1;96m";
    public static final String CYAN = "\033[96m";
    public static final String BLUE = "\033[94m";
    public static final String PURPLE = "\033[95m";
    public static final String GREEN = "\033[92m";
    public static final String GOLD = "\033[93m";
    public static final String RED = "\033[1;91m";
    public static final String MUTED = "\033[90m";
    public static final String RESET = "\033[0m";

    private ConsoleStyle() {}

    /** Foundation rewrites java.class.path. Remember IDE hints before they disappear. */
    static boolean initialize() {
        boolean enabled = resolve(System.getProperty("terminal.ansi"));
        System.setProperty("terminal.ansi", Boolean.toString(enabled));
        return enabled;
    }

    /** A development run can enter Foundation without going through the standalone Main. */
    public static boolean enabled(Boolean terminalOverride) {
        return resolve(terminalOverride == null ? null : terminalOverride.toString());
    }

    private static boolean resolve(String legacy) {
        Map<String, String> env = System.getenv();
        Boolean force = override(System.getProperty("catlands.color", "auto"), legacy, env);
        return force != null ? force : System.console() != null || knownConsole(env) || inIdea();
    }

    static Boolean override(String mode, String legacy, Map<String, String> env) {
        if ("always".equalsIgnoreCase(mode) || "true".equalsIgnoreCase(mode)) return true;
        if ("never".equalsIgnoreCase(mode) || "false".equalsIgnoreCase(mode)) return false;
        if ("true".equalsIgnoreCase(legacy)) return true;
        if ("false".equalsIgnoreCase(legacy)) return false;
        if (env.containsKey("NO_COLOR")) return false;
        String force = env.get("FORCE_COLOR");
        if (force != null) return !"0".equals(force) && !"false".equalsIgnoreCase(force);
        if ("dumb".equalsIgnoreCase(env.get("TERM"))) return false;
        return null;
    }

    static boolean knownConsole(Map<String, String> env) {
        return env.containsKey("WT_SESSION") || env.containsKey("ANSICON")
                || "ON".equalsIgnoreCase(env.get("ConEmuANSI"))
                || "JetBrains-JediTerm".equals(env.get("TERMINAL_EMULATOR"))
                || "vscode".equals(env.get("TERM_PROGRAM"))
                || (env.containsKey("MSYSTEM") && env.containsKey("TERM"));
    }

    private static boolean inIdea() {
        if (Boolean.getBoolean("idea.active") || System.getProperty("java.class.path", "").contains("idea_rt.jar")) return true;
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (arg.startsWith("-javaagent:") && arg.contains("idea_rt.jar")) return true;
        }
        return false;
    }
}
