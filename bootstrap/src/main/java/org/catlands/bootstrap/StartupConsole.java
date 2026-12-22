package org.catlands.bootstrap;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Locale;

/** Console output before Foundation or Log4j exists. One complete line per transfer attempt. */
final class StartupConsole {
    private final PrintStream out;
    private final PrintStream err;
    private final boolean chinese;
    private final boolean color;
    private final long started = System.nanoTime();
    private int total, cached, downloads, startedDownloads, installed, downloaded, extracted;
    private long received;
    private int lastPercent;
    private long lastUpdate;

    StartupConsole() {
        this(System.out, System.err, !"en".equalsIgnoreCase(System.getProperty("catlands.lang")),
                System.console() != null && System.getenv("NO_COLOR") == null && !"dumb".equals(System.getenv("TERM"))
                && (!System.getProperty("os.name").startsWith("Windows") || System.getenv("WT_SESSION") != null
                    || System.getenv("ANSICON") != null || System.getenv("TERM") != null));
    }

    StartupConsole(PrintStream out, PrintStream err, boolean chinese, boolean color) {
        this.out = out;
        this.err = err;
        this.chinese = chinese;
        this.color = color;
    }

    private String text(String zh, String en) {
        return chinese ? zh : en;
    }

    private String paint(int code, String text) {
        return color ? "\033[" + code + "m" + text + "\033[0m" : text;
    }

    private void info(String message) {
        out.println(paint(36, "[CatLands]") + " " + message);
    }

    void welcome(Path directory) {
        String version = Main.class.getPackage().getImplementationVersion();
        String title = "CatLands " + (version == null ? "dev" : version);
        String platform = "Minecraft 1.12.2  |  Outlands + Bukkit / Spigot";
        String runtime = "Java " + System.getProperty("java.version") + "  |  " + System.getProperty("os.name")
                + " " + System.getProperty("os.arch") + "  |  " + text("最大堆 ", "Max heap ") + size(Runtime.getRuntime().maxMemory());
        if ("false".equalsIgnoreCase(System.getProperty("catlands.logo"))) {
            info(title + "  |  " + platform);
            info(runtime);
        } else {
            out.println();
            out.println(paint(36, "   /\\_/\\  ") + "  " + text("欢迎使用 ", "Welcome to ") + paint(96, title));
            out.println(paint(36, "  ( o.o ) ") + "  " + platform);
            out.println(paint(36, "   > ^ <  ") + "  " + runtime);
            out.println();
        }
        info(text("工作目录: ", "Working directory: ") + directory);
    }

    void wrongJava() {
        err.println("[CatLands] " + text("需要 Java 25，当前版本: ", "CatLands requires Java 25. Current Java: ")
                + System.getProperty("java.version") + " (" + System.getProperty("java.home") + ")");
        err.println(text("请用 Java 25 启动。运行 java -version 检查版本: ", "Use java -version to check your Java installation: ")
                + "https://adoptium.net/temurin/releases/?version=25");
    }

    void checking(Path root, int count) {
        total = count;
        info(text("[1/3] 校验运行库", "[1/3] Verifying libraries") + "  |  " + root.getFileName() + "/  |  " + count
                + text(" 项  |  SHA-256", " files  |  SHA-256"));
    }

    void plan(int pending, int network, long bytes, int repairs) {
        cached = total - pending;
        downloads = network;
        if (pending == 0) {
            info(paint(32, "[2/3] " + cached + "/" + total + text(" 项缓存校验通过，无需下载。", " cached files verified. No downloads needed.")));
            return;
        }
        info("[2/3] " + text("复用 ", "Cached: ") + cached + text("  |  待下载 ", "  |  Download: ")
                + network + " (" + size(bytes) + ")" + text("  |  内置 ", "  |  Embedded: ") + (pending - network)
                + (repairs == 0 ? "" : paint(33, text("  |  其中需修复 ", "  |  Repairs: ") + repairs)));
        lastUpdate = System.nanoTime();
    }

    // Allocate a display number when a worker starts, not when it is queued. A retry keeps its number.
    synchronized int attempt(Path target, long bytes, String source, int number, int attempt, int limit, boolean repair) {
        boolean embedded = LibraryInstaller.EMBEDDED.equals(source);
        String file = target.getFileName().toString();
        if (embedded) {
            info(text("[解包] ", "[Extract] ") + file + "  (" + size(bytes) + ")");
            return number;
        }
        if (number == 0) number = ++startedDownloads;
        String action = repair ? text("修复", "Repair") : text("下载", "Download");
        String retry = attempt == 1 ? "" : text(" · 重试 ", " · Retry ") + attempt + "/" + limit;
        // Keep the URL at the end, without trailing punctuation or ANSI escapes, for terminal hyperlinks.
        String name = source.endsWith("/" + file) ? "" : file + "  ";
        info("[" + action + " " + number + "/" + downloads + retry + "] " + name + size(bytes) + "  " + source);
        return number;
    }

    synchronized void failed(Path target, String message, boolean retry) {
        err.println(paint(33, "[CatLands] " + text("传输失败: ", "Transfer failed: ")) + target.getFileName()
                + " | " + message + (retry ? text(" | 即将重试", " | Retrying") : ""));
    }

    // On a slow connection the final large download may outlive all of the other workers.
    // Report bytes separately: no file is counted as installed before its hash is verified.
    synchronized void receiving(Path target, long bytes, long expected) {
        long now = System.nanoTime();
        if (now - lastUpdate < 3_000_000_000L || bytes >= expected) return;
        lastUpdate = now;
        info(text("接收中: ", "Receiving: ") + target.getFileName() + "  " + size(bytes) + " / " + size(expected));
    }

    synchronized void installed(boolean embedded, long bytes) {
        if (embedded) extracted++;
        else {
            downloaded++;
            received += bytes;
        }
        int count = ++installed;
        int pending = total - cached;
        int percent = 100 * count / pending;
        long now = System.nanoTime();
        // Only count verified files already moved into place. Avoid cursor escapes in panel logs.
        if (count != pending && percent / 25 == lastPercent / 25 && now - lastUpdate < 2_000_000_000L) return;
        lastUpdate = now;
        lastPercent = percent;
        int filled = percent / 5;
        String bar = "[" + "====================".substring(0, filled) + "....................".substring(filled) + "]";
        info(paint(32, bar + " " + percent + "%") + "  " + text("已安装 ", "Installed ") + count + "/" + pending);
    }

    void complete() {
        if (cached != total) {
            info(text("运行库就绪: ", "Libraries ready: ") + total + "/" + total
                    + text("  |  下载 ", "  |  Downloaded ") + downloaded + " (" + size(received) + ")"
                    + text("  |  解包 ", "  |  Extracted ") + extracted + text("  |  复用 ", "  |  Cached ") + cached
                    + String.format(Locale.ROOT, "  |  %.2f s", (System.nanoTime() - started) / 1e9));
        }
        info(text("[3/3] 启动 Foundation，检查 Minecraft 服务端补丁。",
                "[3/3] Starting Foundation and checking Minecraft server patches."));
    }

    void abort(Exception failure) {
        err.println(paint(31, "[CatLands] " + text("启动中止: ", "Startup stopped: ")) + failure.getMessage());
        err.println(text("请检查上方下载地址、网络和 libraries/ 目录写入权限。重新启动会复用已校验的文件。",
                "Check the download URLs, connectivity and write access to libraries/. Restart to reuse verified files."));
        if (Boolean.getBoolean("catlands.debug")) failure.printStackTrace(err);
    }

    static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format(Locale.ROOT, "%.1f KiB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MiB", bytes / 1048576.0);
        return String.format(Locale.ROOT, "%.1f GiB", bytes / 1073741824.0);
    }
}
