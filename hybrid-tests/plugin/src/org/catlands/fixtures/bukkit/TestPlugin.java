package org.catlands.fixtures.bukkit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

/** Public 1.12.2 Bukkit API only: this probe also works with an empty mods directory. */
public final class TestPlugin extends JavaPlugin implements Listener {
    private final Map<UUID, String> armed = new HashMap<>();
    private final Map<UUID, String> pending = new HashMap<>();
    private int commands;
    private boolean loaded;

    @Override
    public void onLoad() {
        loaded = true;
        pass("plugin.load");
    }

    @Override
    public void onEnable() {
        verify("plugin.postworld", loaded && !Bukkit.getWorlds().isEmpty());
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskLater(this, this::checkRuntime, 5L);
    }

    private void checkRuntime() {
        try {
            verify("plugin.tick", isEnabled() && Bukkit.isPrimaryThread());
            int before = commands;
            boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "catlandstestplugin:cltest ping");
            verify("plugin.command", ok && commands == before + 1);
            checkInventory(Material.DIAMOND, "plugin.inventory");
            if (Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) pass("sample.luckperms");
            Material token = Material.getMaterial("CATLANDSTEST_TOKEN");
            if (token != null) {
                checkInventory(token, "hybrid.inventory");
                Permission permission = Bukkit.getPluginManager().getPermission("catlandstest.use");
                verify("hybrid.permission", permission != null && permission.getDefault() == PermissionDefault.FALSE);
                for (int id : new int[] {0, -1, 1, 72}) {
                    verify("hybrid.world." + id, Bukkit.getWorlds().stream().anyMatch(w -> environment(w) == id));
                }
            }
            if (Boolean.getBoolean("catlands.fixture.interactions")) new InteractionListener().run(this);
            if (Boolean.getBoolean("catlands.fixture.registry")) RegressionListener.registry(this);
            if (Boolean.getBoolean("catlands.fixture.regressions")) new RegressionListener().run(this);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            getLogger().log(Level.SEVERE, "CLTEST FAIL plugin.runtime", ex);
        }
    }

    private void checkInventory(Material material, String id) {
        ItemStack input = new ItemStack(material, 2, (short) 7);
        ItemMeta meta = input.getItemMeta();
        meta.setDisplayName("CatLands probe");
        input.setItemMeta(meta);
        Inventory inventory = Bukkit.createInventory(null, 9);
        inventory.setItem(0, input);
        ItemStack moved = inventory.getItem(0).clone();
        inventory.clear(0);
        inventory.setItem(8, moved);
        ItemStack result = inventory.getItem(8);
        verify(id, inventory.getItem(0) == null && result != null && result.getType() == material
                && result.getAmount() == 2 && result.getDurability() == 7 && result.hasItemMeta()
                && "CatLands probe".equals(result.getItemMeta().getDisplayName()));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && "ping".equals(args[0])) {
            commands++;
            sender.sendMessage("CatLands TestPlugin pong");
            return true;
        }
        if (!(sender instanceof Player) || args.length != 2 || !"cancel".equals(args[0])) return false;
        UUID id = ((Player) sender).getUniqueId();
        switch (args[1]) {
            case "break":
            case "place":
            case "damage":
                armed.put(id, args[1]);
                sender.sendMessage("CatLands: will cancel your next " + args[1] + " until logout or /cltest cancel off");
                return true;
            case "off":
                armed.remove(id);
                return true;
            default:
                return false;
        }
    }

    // Observe the effect after the server has applied or rolled back the action, not just isCancelled().
    private void cancel(Player player, String action, Cancellable event, BooleanSupplier rolledBack) {
        UUID id = player.getUniqueId();
        if (action.equals(pending.get(id))) {
            event.setCancelled(true);
            verify("player.duplicate." + action, false);
            return;
        }
        if (!armed.remove(id, action)) return;
        event.setCancelled(true);
        pending.put(id, action);
        Bukkit.getScheduler().runTask(this, () -> {
            pending.remove(id);
            verify("player." + action, player.isOnline() && event.isCancelled() && rolledBack.getAsBoolean());
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        BlockState old = event.getBlock().getState();
        cancel(event.getPlayer(), "break", event, () -> unchanged(old));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        BlockState old = event.getBlockReplacedState();
        Player player = event.getPlayer();
        ItemStack original = event.getItemInHand().clone();
        cancel(player, "place", event, () -> {
            ItemStack held = event.getHand() == EquipmentSlot.OFF_HAND
                    ? player.getInventory().getItemInOffHand() : player.getInventory().getItemInMainHand();
            return unchanged(old) && original.equals(held);
        });
    }

    private static boolean unchanged(BlockState old) {
        Block block = old.getBlock();
        return block.getType() == old.getType() && block.getData() == old.getRawData();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player) || event.getFinalDamage() <= 0) return;
        Player player = (Player) event.getEntity();
        double health = player.getHealth();
        cancel(player, "damage", event, () -> player.getHealth() >= health);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        pass("player.join");
        pass("player.world." + environment(event.getPlayer().getWorld()));
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        if (!event.getFrom().equals(event.getPlayer().getWorld())) {
            pass("player.world." + environment(event.getPlayer().getWorld()));
        }
    }

    private static int environment(World world) {
        return world.getEnvironment().getId();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        armed.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public void onDisable() {
        pass("plugin.stopped");
    }

    void verify(String id, boolean result) {
        if (result) pass(id);
        else getLogger().severe("CLTEST FAIL " + id);
    }

    private void pass(String id) {
        getLogger().info("CLTEST PASS " + id);
    }
}
