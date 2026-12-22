package org.catlands.fixtures.bukkit;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

/** Only installed for one synchronous action sequence initiated by the test plugin. */
public final class InteractionListener implements Listener {
    private static final UUID ACTOR = UUID.fromString("753ecb8a-434c-4af1-bb81-ebb3f3ac8a1e");
    private final Capture destroy = new Capture();
    private final Capture place = new Capture();
    private final Capture damage = new Capture();

    void run(TestPlugin plugin) throws ReflectiveOperationException {
        if (!Bukkit.isPrimaryThread() || !Bukkit.getOnlinePlayers().isEmpty()) {
            throw new IllegalStateException("Interaction probe requires an empty test server on its main thread");
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try {
            Class.forName("org.catlands.fixtures.mod.InteractionProbe").getMethod("run").invoke(null);
            plugin.verify("interaction.break-event", destroy.once());
            plugin.verify("interaction.place-event", place.once());
            plugin.verify("interaction.damage-event", damage.once());
        } finally {
            HandlerList.unregisterAll(this);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent event) {
        if (!ACTOR.equals(event.getPlayer().getUniqueId())) return;
        destroy.cancel(event, expected(event.getBlock(), 248));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent event) {
        if (!ACTOR.equals(event.getPlayer().getUniqueId())) return;
        place.cancel(event, event.canBuild() && expected(event.getBlockAgainst(), 248)
                && expected(event.getBlockPlaced(), 249) && event.getBlockReplacedState().getType() == Material.AIR);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!ACTOR.equals(event.getDamager().getUniqueId())) return;
        damage.cancel(event, event.getEntityType() == EntityType.PIG && event.getCause() == DamageCause.ENTITY_ATTACK
                && event.getEntity().getWorld().getEnvironment().getId() == 72 && event.getFinalDamage() > 0);
    }

    private static boolean expected(Block block, int y) {
        return block.getWorld().getEnvironment().getId() == 72 && block.getX() == 8 && block.getY() == y
                && block.getZ() == 8 && block.getType() == Material.STONE;
    }

    private static final class Capture {
        private Cancellable captured;
        private int calls;

        void cancel(Cancellable event, boolean valid) {
            ++calls;
            if (!event.isCancelled() && valid) captured = event;
            event.setCancelled(true);
        }

        boolean once() {
            return calls == 1 && captured != null && captured.isCancelled();
        }
    }
}
