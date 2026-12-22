package org.catlands.fixtures.bukkit;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/** Optional probes. Keep the plugin usable on the public Spigot API without these server extensions. */
public final class RegressionListener implements Listener {
    private static final UUID ACTOR = UUID.fromString("28d508c1-59fd-440f-84ca-37bb4142577f");
    private int damageEvents;
    private int dragEvents;

    static void registry(TestPlugin plugin) throws ReflectiveOperationException {
        Method key = Material.class.getMethod("getForgeKey");
        Method itemId = Material.class.getMethod("getItemId");
        Material first = Material.getMaterial("catlandstest:probe-one");
        Material second = Material.getMaterial("catlandstest:probeone");
        plugin.verify("registry.alias", first != null && second != null && first != second
                && !first.name().equals(second.name()) && Material.valueOf(first.name()) == first
                && Material.valueOf(second.name()) == second && "catlandstest:probe-one".equals(key.invoke(first))
                && "catlandstest:probeone".equals(key.invoke(second)));

        String grass = "biomesoplenty:grass";
        Material block = (Material) Material.class.getMethod("getBlockMaterial", String.class).invoke(null, grass);
        Material item = Material.getMaterial(grass);
        boolean paired = block != null && item != null && block != item && block.getId() != item.getId()
                && grass.equals(key.invoke(block)) && grass.equals(key.invoke(item))
                && (int) itemId.invoke(block) == item.getId() && new ItemStack(block).getType() == item;
        plugin.verify("registry.bop", paired);
        if (!paired) return;
        plugin.getLogger().info("BOP grass: block=" + block.getId() + ", item=" + item.getId());
        ItemStack input = new ItemStack(block, 2, (short) 1);
        Map<String, Object> data = new HashMap<>(input.serialize());
        // A canonical key must take precedence over an old or ambiguous enum alias.
        data.put("type", "STONE");
        ItemStack restored = ItemStack.deserialize(data);
        plugin.verify("registry.serialize", grass.equals(data.get("forge-key")) && restored.getType() == item
                && restored.getAmount() == 2 && restored.getDurability() == 1);
    }

    void run(TestPlugin plugin) throws ReflectiveOperationException {
        if (!Bukkit.isPrimaryThread() || !Bukkit.getOnlinePlayers().isEmpty()) {
            throw new IllegalStateException("Regression tests require an empty dedicated test server");
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try {
            Class.forName("org.catlands.fixtures.mod.RegressionProbe").getMethod("run").invoke(null);
            plugin.verify("regression.hurt-event", damageEvents == 0);
            plugin.verify("regression.drag-event", dragEvents == 2);
        } finally {
            HandlerList.unregisterAll(this);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void damage(EntityDamageByEntityEvent event) {
        if (!ACTOR.equals(event.getDamager().getUniqueId())) return;
        damageEvents++;
        // This callback must not be able to revive an attack Forge has already cancelled.
        event.setDamage(4.0);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        if (!ACTOR.equals(event.getWhoClicked().getUniqueId())) return;
        if (++dragEvents == 1) event.setCancelled(true);
    }
}
