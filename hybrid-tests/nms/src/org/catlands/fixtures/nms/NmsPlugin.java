package org.catlands.fixtures.nms;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.minecraft.server.v1_12_R1.ItemStack;
import net.minecraft.server.v1_12_R1.NBTTagCompound;
import net.minecraftforge.server.permission.PermissionAPI;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.v1_12_R1.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Compiled against versioned Spigot descriptors, not the loader's runtime names. */
public final class NmsPlugin extends JavaPlugin {
    private final String session = UUID.randomUUID().toString();

    @Override
    public void onEnable() {
        try {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("probe", "direct");
            verify("nms.direct", "direct".equals(tag.getString("probe")));

            Class<?> nbt = Class.forName("net.minecraft.server.v1_12_R1.NBTTagCompound");
            nbt.getMethod("setString", String.class, String.class).invoke(tag, "probe", "reflection");
            verify("nms.reflection", nbt == NBTTagCompound.class
                    && "reflection".equals(nbt.getDeclaredMethod("getString", String.class).invoke(tag, "probe"))
                    && Map.class.isAssignableFrom(nbt.getDeclaredField("map").getType()));

            checkRoundTrip(Material.DIAMOND, "nms.nbt");
            Material token = Material.getMaterial("CATLANDSTEST_TOKEN");
            if (token != null) checkRoundTrip(token, "hybrid.nbt");
            verify("nms.startup", Bukkit.getWorlds().isEmpty());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            getLogger().log(Level.SEVERE, "CLTEST FAIL nms.startup", ex);
        }
    }

    private org.bukkit.inventory.ItemStack tagged(Material material, String owner) {
        ItemStack stack = CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(material, 2, (short) 7));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("CatLandsSession", session);
        tag.setString("CatLandsOwner", owner);
        stack.setTag(tag);
        return CraftItemStack.asBukkitCopy(stack);
    }

    private void checkRoundTrip(Material material, String id) {
        org.bukkit.inventory.ItemStack converted = tagged(material, "probe");
        ItemStack result = CraftItemStack.asNMSCopy(converted);
        NBTTagCompound tag = result.getTag();
        verify(id, converted.getType() == material && result.getCount() == 2 && result.getData() == 7
                && tag != null && session.equals(tag.getString("CatLandsSession"))
                && "probe".equals(tag.getString("CatLandsOwner")));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player) || args.length != 1) return false;
        Player player = (Player) sender;
        String action = args[0];
        if (command.getName().equals("clperm")) {
            if (!"allow".equals(action) && !"deny".equals(action)) return false;
            boolean desired = "allow".equals(action);
            GameProfile profile = new GameProfile(player.getUniqueId(), player.getName());
            boolean forge = PermissionAPI.hasPermission(profile, "catlandstest.use", null);
            boolean bukkit = player.hasPermission("catlandstest.use");
            verify("player.permission." + action, Bukkit.getPluginManager().isPluginEnabled("LuckPerms")
                    && Bukkit.getPluginManager().getPermission("catlandstest.use") != null
                    && desired == forge && forge == bukkit);
            sender.sendMessage("catlandstest.use: Forge=" + forge + ", Bukkit=" + bukkit);
            return true;
        }

        Material token = Material.getMaterial("CATLANDSTEST_TOKEN");
        if (token == null) {
            sender.sendMessage("Install the CatLands TestMod first.");
            return true;
        }
        String owner = player.getUniqueId().toString();
        if ("issue".equals(action)) {
            if (player.getInventory().firstEmpty() < 0) {
                sender.sendMessage("Free one inventory slot first.");
                return true;
            }
            boolean added = player.getInventory().addItem(tagged(token, owner)).isEmpty();
            verify("player.issued", added);
            if (added) sender.sendMessage("Move the token to another slot, restart the server, then /clnms verify.");
            return true;
        }
        if (!"verify".equals(action)) return false;
        boolean restored = false;
        for (org.bukkit.inventory.ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType() != token) continue;
            ItemStack stack = CraftItemStack.asNMSCopy(item);
            NBTTagCompound tag = stack.getTag();
            if (tag == null || !owner.equals(tag.getString("CatLandsOwner"))) continue;
            String issued = tag.getString("CatLandsSession");
            if (!issued.isEmpty() && !session.equals(issued) && stack.getCount() == 2 && stack.getData() == 7) {
                restored = true;
                break;
            }
        }
        verify("player.restored", restored);
        sender.sendMessage("Earlier-session token and NBT restored: " + restored);
        return true;
    }

    @Override
    public void onDisable() {
        getLogger().info("CLTEST PASS nms.stopped");
    }

    private void verify(String id, boolean result) {
        if (result) getLogger().info("CLTEST PASS " + id);
        else getLogger().severe("CLTEST FAIL " + id);
    }
}
