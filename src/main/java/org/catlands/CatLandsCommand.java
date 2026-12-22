package org.catlands;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraftforge.fml.common.Loader;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.defaults.BukkitCommand;
import org.bukkit.plugin.Plugin;

public final class CatLandsCommand extends BukkitCommand {
    private static final String STATUS = "catlands.command.status";

    public CatLandsCommand() {
        super("catlands", "Show CatLands version or server status", "/catlands [version|status]", List.of());
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        String action = args.length == 0 ? "version" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1 || !(action.equals("version") || action.equals("status"))) {
            sender.sendMessage(getUsage());
        } else if (action.equals("version")) {
            sender.sendMessage(CatLands.description());
        } else if (!sender.hasPermission(STATUS)) {
            sender.sendMessage("Missing permission: " + STATUS);
        } else {
            Plugin[] plugins = Bukkit.getPluginManager().getPlugins();
            long enabled = Arrays.stream(plugins).filter(Plugin::isEnabled).count();
            sender.sendMessage(CatLands.NAME + " | Players: " + Bukkit.getOnlinePlayers().size() + "/" + Bukkit.getMaxPlayers()
                    + " | Worlds: " + Bukkit.getWorlds().size() + " | Active FML entries: " + Loader.instance().getActiveModList().size()
                    + " | Plugins: " + enabled + "/" + plugins.length);
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length != 1) return List.of();
        return List.of("version", "status").stream()
                .filter(s -> !s.equals("status") || sender.hasPermission(STATUS))
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
