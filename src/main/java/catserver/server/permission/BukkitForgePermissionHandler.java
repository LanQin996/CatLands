package catserver.server.permission;

import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.permission.DefaultPermissionLevel;
import net.minecraftforge.server.permission.IPermissionHandler;
import net.minecraftforge.server.permission.context.IContext;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import net.minecraftforge.server.permission.DefaultPermissionHandler;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Collection;
import java.util.Set;

public class BukkitForgePermissionHandler implements IPermissionHandler {
    private final DefaultPermissionHandler defaults = DefaultPermissionHandler.INSTANCE;
    private volatile PluginManager plugins;

    /** The loader must install the handler in pre-init, before a CraftServer exists. */
    public synchronized void attach(PluginManager manager) {
        for (String node : defaults.getRegisteredNodes()) {
            publish(manager, node, defaults.getDefaultPermissionLevel(node), defaults.getNodeDescription(node));
        }
        plugins = manager;
    }

    public static void registerDefaultPermission(String name, DefaultPermissionLevel level, String desc) {
        publish(Bukkit.getPluginManager(), name, level, desc);
    }

    private static void publish(PluginManager manager, String name, DefaultPermissionLevel level, String desc) {
        if (manager.getPermission(name) != null) return;
        PermissionDefault permissionDefault = switch (level) {
            case ALL -> PermissionDefault.TRUE;
            case OP -> PermissionDefault.OP;
            default -> PermissionDefault.FALSE;
        };
        manager.addPermission(new Permission(name, desc, permissionDefault));
    }

    @Override
    public synchronized void registerNode(String node, DefaultPermissionLevel level, String desc) {
        defaults.registerNode(node, level, desc);
        if (plugins != null) publish(plugins, node, level, desc);
    }

    @Override
    public Collection<String> getRegisteredNodes() {
        Set<String> nodes = new HashSet<>(defaults.getRegisteredNodes());
        if (plugins != null) for (Permission permission : plugins.getPermissions()) nodes.add(permission.getName());
        return Set.copyOf(nodes);
    }

    @Override
    public boolean hasPermission(GameProfile profile, String node, @Nullable IContext context) {
        if (plugins != null) {
            EntityPlayer entity = context == null ? null : context.getPlayer();
            if (entity != null) return entity.getBukkitEntity().hasPermission(node);
            Player online = profile.getId() == null ? null : Bukkit.getPlayer(profile.getId());
            if (online != null) return online.hasPermission(node);
        }
        // No online player or provider yet: retain Forge defaults, including NONE for unknown nodes.
        Permission permission = plugins == null ? null : plugins.getPermission(node);
        if (permission == null) {
            switch (defaults.getDefaultPermissionLevel(node)) {
                case ALL: return true;
                case NONE: return false;
                case OP: break;
            }
        }
        MinecraftServer server = MinecraftServer.getServerInst();
        boolean op = server != null && server.getPlayerList() != null && server.getPlayerList().canSendCommands(profile);
        return permission == null ? op : permission.getDefault().getValue(op);
    }

    @Override
    public String getNodeDescription(String node) {
        Permission permission = plugins == null ? null : plugins.getPermission(node);
        return permission == null ? defaults.getNodeDescription(node) : permission.getDescription();
    }
}
