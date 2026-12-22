package org.catlands.fixtures.mod;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import static net.minecraftforge.fml.relauncher.ReflectionHelper.findField;
import static net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod;

/** Headless probes for both MCP and SRG runtimes; all actors are local to this run. */
public final class RegressionProbe {
    private static final GameProfile ACTOR = new GameProfile(
            UUID.fromString("28d508c1-59fd-440f-84ca-37bb4142577f"), "[CatLandsQA]");
    private static final Method COUNT = findMethod(ItemStack.class, "getCount", "func_190916_E");
    private static final Method POSITION = findMethod(Entity.class, "setPosition", "func_70107_b", double.class, double.class, double.class);
    private static final Item TOKEN = ForgeRegistries.ITEMS.getValue(new ResourceLocation(TestMod.ID, "token"));
    private EntityPig victim;
    private int cancellations;

    public static void run() throws ReflectiveOperationException {
        if (!Boolean.getBoolean("catlands.fixture.regressions")) throw new IllegalStateException("Probe disabled");
        WorldServer target = DimensionManager.getWorld(TestMod.DIMENSION);
        WorldServer end = DimensionManager.getWorld(1);
        if (target == null || end == null || end == target || target == DimensionManager.getWorld(0)) {
            throw new IllegalStateException("Expected separate End and test dimensions");
        }
        FakePlayer actor = new FakePlayer(target, ACTOR);
        new RegressionProbe().cancelHurt(target, actor);
        drag(actor);
        changeDimension(end, target);
    }

    private void cancelHurt(WorldServer world, FakePlayer actor) throws ReflectiveOperationException {
        victim = new EntityPig(world);
        Method getHealth = findMethod(EntityLivingBase.class, "getHealth", "func_110143_aJ");
        float previous = (float) getHealth.invoke(victim);
        MinecraftForge.EVENT_BUS.register(this);
        try {
            boolean hurt = (boolean) findMethod(EntityLivingBase.class, "attackEntityFrom", "func_70097_a",
                    DamageSource.class, float.class).invoke(victim, new EntityDamageSource("player", actor), 3.0F);
            TestMod.verify("regression.hurt", cancellations == 1 && !hurt && (float) getHealth.invoke(victim) == previous);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void cancel(LivingHurtEvent event) {
        if (event.getEntityLiving() == victim) {
            cancellations++;
            event.setCanceled(true);
        }
    }

    private static void drag(FakePlayer actor) throws ReflectiveOperationException {
        InventoryPlayer inventory = (InventoryPlayer) findField(EntityPlayer.class, "inventory", "field_71071_by").get(actor);
        Container window = (Container) findField(EntityPlayer.class, "openContainer", "field_71070_bA").get(actor);
        Method slot = findMethod(InventoryPlayer.class, "getStackInSlot", "func_70301_a", int.class);
        Method getCursor = findMethod(InventoryPlayer.class, "getItemStack", "func_70445_o");
        Method click = findMethod(Container.class, "slotClick", "func_184996_a", int.class, int.class, ClickType.class, EntityPlayer.class);
        findMethod(InventoryPlayer.class, "setItemStack", "func_70437_b", ItemStack.class).invoke(inventory, new ItemStack(TOKEN, 5));
        boolean valid = true;
        for (int pass = 0; pass < 2; ++pass) {
            // Left drag over the first two storage slots. Bukkit cancels the first sequence only.
            click.invoke(window, -999, 0, ClickType.QUICK_CRAFT, actor);
            click.invoke(window, 9, 1, ClickType.QUICK_CRAFT, actor);
            click.invoke(window, 10, 1, ClickType.QUICK_CRAFT, actor);
            click.invoke(window, -999, 2, ClickType.QUICK_CRAFT, actor);
            int cursor = (int) COUNT.invoke(getCursor.invoke(inventory));
            int a = (int) COUNT.invoke(slot.invoke(inventory, 9));
            int b = (int) COUNT.invoke(slot.invoke(inventory, 10));
            valid &= cursor + a + b == 5 && a == b && a == pass * 2;
        }
        TestMod.verify("regression.drag", valid);
    }

    private static void changeDimension(WorldServer end, WorldServer target) throws ReflectiveOperationException {
        // Use an unspawned source and clean up the destination entity even if a later assertion fails.
        EntityArmorStand stand = new EntityArmorStand(end, 10.5, 245, 10.5);
        EntityEquipmentSlot slot = EntityEquipmentSlot.MAINHAND;
        findMethod(EntityLivingBase.class, "setItemStackToSlot", "func_184201_a", EntityEquipmentSlot.class, ItemStack.class)
                .invoke(stand, slot, new ItemStack(TOKEN, 3, 7));
        int[] calls = {0};
        Entity moved = stand.changeDimension(TestMod.DIMENSION, (world, entity, yaw) -> {
            if (world == target) calls[0]++;
            try {
                POSITION.invoke(entity, 12.5, 246.0, 12.5);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        });
        if (moved == null) {
            TestMod.verify("regression.dimension", false);
            return;
        }
        Method getWorld = findMethod(Entity.class, "getEntityWorld", "func_130014_f_");
        World actual = (World) getWorld.invoke(moved);
        try {
            Object pos = findMethod(Entity.class, "getPosition", "func_180425_c").invoke(moved);
            UUID id = (UUID) findMethod(Entity.class, "getUniqueID", "func_110124_au").invoke(stand);
            TestMod.verify("regression.dimension", calls[0] == 1 && actual == target && new BlockPos(12, 246, 12).equals(pos)
                    && findMethod(WorldServer.class, "getEntityFromUuid", "func_175733_a", UUID.class).invoke(target, id) == moved);
            ItemStack equipped = (ItemStack) findMethod(EntityLivingBase.class, "getItemStackFromSlot", "func_184582_a", EntityEquipmentSlot.class)
                    .invoke(moved, slot);
            TestMod.verify("regression.equipment", (int) COUNT.invoke(equipped) == 3
                    && findMethod(ItemStack.class, "getItem", "func_77973_b").invoke(equipped) == TOKEN
                    && (int) findMethod(ItemStack.class, "getMetadata", "func_77960_j").invoke(equipped) == 7);
        } finally {
            findMethod(World.class, "removeEntityDangerously", "func_72973_f", Entity.class).invoke(actual, moved);
        }
    }
}
