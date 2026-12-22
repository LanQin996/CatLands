package org.catlands;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.MarkerManager;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

/** Dedicated-server milestones, after the standalone launcher has handed off to Foundation. */
public final class StartupGuide {
    private static final Logger LOG = LogManager.getLogger(CatLands.NAME);
    private static final boolean ENGLISH = "en".equalsIgnoreCase(System.getProperty("catlands.lang"));

    private StartupGuide() {}

    private static String text(String zh, String en) {
        return ENGLISH ? en : zh;
    }

    public static void eula(File file) {
        if (!file.isFile() || !file.canRead()) {
            LOG.error(text("无法创建或读取 {}，请检查工作目录权限后重启。",
                    "Cannot create or read {}. Check directory permissions before restarting."), file.getAbsolutePath());
            return;
        }
        LOG.info(MarkerManager.getMarker("CATLANDS_EULA"), text("[EULA] 尚未同意协议，服务端将退出。请先阅读 Minecraft 最终用户许可协议: {}",
                "[EULA] You need to agree to the EULA before starting Minecraft: {}"), "https://aka.ms/MinecraftEULA");
        LOG.info(text("协议文件: {}", "EULA file: {}"), file.getAbsolutePath());
        LOG.info(MarkerManager.getMarker("CATLANDS_EULA"), text("如果同意，请将 eula=false 改为 eula=true，保存文件后重新运行启动命令。",
                "If you agree, change eula=false to eula=true, save the file and run the same command again."));
    }

    public static void mods() {
        LOG.info(MarkerManager.getMarker("CATLANDS_MODS"), text("[模组] 正在初始化 Forge 模组。模组放在 mods/，混合端配置见 catlands.yml。",
                "[Mods] Initializing Forge mods from mods/. Hybrid settings: catlands.yml."));
    }

    public static void plugins(File directory) {
        LOG.info(MarkerManager.getMarker("CATLANDS_PLUGINS"), text("[插件] 正在加载 Bukkit / Spigot 插件: {}", "[Plugins] Loading Bukkit / Spigot plugins from {}"),
                directory.getAbsolutePath());
    }

    public static void worlds(String name) {
        LOG.info(MarkerManager.getMarker("CATLANDS_WORLDS"), text("[世界] 正在准备主世界 {} 和其他维度。首次生成出生点可能需要一些时间。",
                "[Worlds] Preparing {} and other dimensions. Generating spawn for the first time may take a while."), name);
    }

    public static void bindFailed(String host, int port, File settings) {
        LOG.error(text("未能监听 {}。请检查端口是否已被占用，以及 {} 中的 server-ip 和 server-port。",
                "Cannot listen on {}. Check for a busy port and review server-ip and server-port in {}."),
                endpoint(host, port), settings.getAbsolutePath());
    }

    static String endpoint(String host, int port) {
        if (host == null || host.isEmpty()) host = "*";
        else if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]";
        return host + ":" + port;
    }

    /** Called only once FML has completed its server-started callbacks and allowed logins. */
    public static void ready(Server server, String host, int port) {
        Plugin[] plugins = server.getPluginManager().getPlugins();
        int enabled = 0;
        for (Plugin plugin : plugins) if (plugin.isEnabled()) enabled++;
        String elapsed = String.format(Locale.ROOT, "%.1f", ManagementFactory.getRuntimeMXBean().getUptime() / 1000.0);
        LOG.info(MarkerManager.getMarker("CATLANDS_READY"), text("[就绪] 已开放玩家连接  |  监听 {}  |  启动耗时 {} 秒",
                "[Ready] Accepting players  |  Listening on {}  |  Startup: {} s"), endpoint(host, port), elapsed);
        LOG.info(text("世界 {}  |  FML 组件 {}（含内置）  |  插件 {}/{} 已启用",
                "Worlds: {}  |  FML entries: {} (including built-ins)  |  Plugins enabled: {}/{}"),
                server.getWorlds().size(), Loader.instance().getActiveModList().size(), enabled, plugins.length);
        if (enabled < plugins.length) {
            LOG.warn(text("有插件未启用。输入 plugins 查看状态，详细原因见 logs/latest.log。",
                    "Some plugins are disabled. Run plugins and check logs/latest.log for details."));
        }
        LOG.info(MarkerManager.getMarker("CATLANDS_COMMANDS"), text("控制台命令: catlands status 查看状态  |  help 查看帮助  |  stop 保存并关服",
                "Console: catlands status for status  |  help for commands  |  stop to save and shut down"));
    }
}
