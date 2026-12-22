package org.catlands.bootstrap;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Locale;

import static org.catlands.bootstrap.ConsoleStyle.*;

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
                Boolean.getBoolean("terminal.ansi"));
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

    private String paint(String style, String value) {
        return color && !value.isEmpty() ? style + value + RESET : value;
    }

    private String divider() {
        return paint(MUTED, "  |  ");
    }

    private void info(String message) {
        out.println(paint(CYAN, "[CatLands]") + " " + message);
    }

    void welcome(Path directory) {
        String version = Main.class.getPackage().getImplementationVersion();
        String title = paint(BRAND, "CatLands") + " " + paint(PURPLE, version == null ? "dev" : version);
        String platform = "Minecraft " + paint(CYAN, "1.12.2") + divider()
                + paint(BLUE, "Outlands") + " + " + paint(PURPLE, "Bukkit / Spigot");
        String runtime = "Java " + paint(CYAN, System.getProperty("java.version")) + divider() + System.getProperty("os.name")
                + " " + System.getProperty("os.arch") + divider() + text("最大堆 ", "Max heap ")
                + paint(CYAN, size(Runtime.getRuntime().maxMemory()));
        if ("false".equalsIgnoreCase(System.getProperty("catlands.logo"))) {
            out.println(title + divider() + platform);
            info(runtime);
        } else {
            out.println();
            out.println(paint(BRAND, "   /\\_/\\  ") + "  " + text("欢迎使用 ", "Welcome to ") + title);
            out.println(paint(BRAND, "  ( ") + paint(GOLD, "o.o") + paint(BRAND, " ) ") + "  " + platform);
            out.println(paint(CYAN, "   > ^ <  ") + "  " + runtime);
            out.println();
        }
        info(text("工作目录: ", "Working directory: ") + paint(BLUE, directory.toString()));
    }

    void wrongJava() {
        err.println(paint(RED, "[CatLands] " + text("需要 Java 25，当前版本: ", "CatLands requires Java 25. Current Java: "))
                + System.getProperty("java.version") + " (" + System.getProperty("java.home") + ")");
        err.println(text("请用 Java 25 启动。运行 java -version 检查版本: ", "Use java -version to check your Java installation: ")
                + paint(CYAN, "https://adoptium.net/temurin/releases/?version=25"));
    }

    void checking(Path root, int count) {
        total = count;
        info(paint(PURPLE, "[1/3]") + text(" 校验运行库", " Verifying libraries") + divider() + root.getFileName() + "/"
                + divider() + paint(CYAN, count + text(" 项", " files")) + divider() + "SHA-256");
    }

    void plan(int pending, int network, long bytes, int repairs) {
        cached = total - pending;
        downloads = network;
        if (pending == 0) {
            info(paint(PURPLE, "[2/3]") + " " + paint(GREEN, cached + "/" + total)
                    + text(" 项缓存校验通过，无需下载。", " cached files verified. No downloads needed."));
            return;
        }
        info(paint(PURPLE, "[2/3]") + text(" 复用 ", " Cached: ") + cached + divider() + text("待下载 ", "Download: ")
                + paint(CYAN, network + " (" + size(bytes) + ")") + divider() + text("内置 ", "Embedded: ") + (pending - network)
                + (repairs == 0 ? "" : divider() + paint(GOLD, text("其中需修复 ", "Repairs: ") + repairs)));
        lastUpdate = System.nanoTime();
    }

    // Allocate a display number when a worker starts, not when it is queued. A retry keeps its number.
    synchronized int attempt(Path target, long bytes, String source, int number, int attempt, int limit, boolean repair) {
        boolean embedded = LibraryInstaller.EMBEDDED.equals(source);
        String file = target.getFileName().toString();
        if (embedded) {
            info(paint(PURPLE, text("[解包] ", "[Extract] ")) + file + "  (" + size(bytes) + ")");
            return number;
        }
        if (number == 0) number = ++startedDownloads;
        String action = repair ? text("修复", "Repair") : text("下载", "Download");
        String retry = attempt == 1 ? "" : text(" · 重试 ", " · Retry ") + attempt + "/" + limit;
        // Color the entire URL in one span. Never split a copyable link with ANSI codes.
        String name = source.endsWith("/" + file) ? "" : file + "  ";
        String label = "[" + action + " " + number + "/" + downloads + retry + "]";
        info(paint(repair || attempt > 1 ? GOLD : BLUE, label) + " " + name + size(bytes) + "  " + paint(CYAN, source));
        return number;
    }

    synchronized void failed(Path target, String message, boolean retry) {
        err.println(paint(retry ? GOLD : RED, "[CatLands] " + text("传输失败: ", "Transfer failed: ")) + target.getFileName()
                + " | " + message + (retry ? paint(GOLD, text(" | 即将重试", " | Retrying")) : ""));
    }

    // On a slow connection the final large download may outlive all of the other workers.
    // Report bytes separately: no file is counted as installed before its hash is verified.
    synchronized void receiving(Path target, long bytes, long expected) {
        long now = System.nanoTime();
        if (now - lastUpdate < 3_000_000_000L || bytes >= expected) return;
        lastUpdate = now;
        info(paint(BLUE, text("接收中: ", "Receiving: ")) + target.getFileName() + "  "
                + paint(CYAN, size(bytes)) + " / " + size(expected));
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
        String accent = count == pending ? GREEN : CYAN;
        String bar = "[" + paint(accent, "====================".substring(0, filled))
                + paint(MUTED, "....................".substring(filled)) + "]";
        info(bar + " " + paint(accent, percent + "%") + "  " + text("已安装 ", "Installed ") + count + "/" + pending);
    }

    void complete() {
        if (cached != total) {
            info(paint(GREEN, text("运行库就绪: ", "Libraries ready: ") + total + "/" + total)
                    + divider() + text("下载 ", "Downloaded ") + downloaded + " (" + size(received) + ")"
                    + divider() + text("解包 ", "Extracted ") + extracted + divider() + text("复用 ", "Cached ") + cached
                    + divider() + String.format(Locale.ROOT, "%.2f s", (System.nanoTime() - started) / 1e9));
        }
        info(paint(PURPLE, "[3/3]") + text(" 启动 Foundation，检查 Minecraft 服务端补丁。",
                " Starting Foundation and checking Minecraft server patches."));
    }

    void abort(Exception failure) {
        err.println(paint(RED, "[CatLands] " + text("启动中止: ", "Startup stopped: ")) + failure.getMessage());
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
