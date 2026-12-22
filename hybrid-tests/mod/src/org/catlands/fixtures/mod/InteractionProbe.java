package org.catlands.fixtures.mod;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import static net.minecraftforge.fml.relauncher.ReflectionHelper.findField;
import static net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod;

/** Called synchronously by the temporary Bukkit listeners. Neither entity is added to the world or the player list. */
public final class InteractionProbe {
    private static final GameProfile ACTOR = new GameProfile(
            UUID.fromString("753ecb8a-434c-4af1-bb81-ebb3f3ac8a1e"), "[CatLandsTest]");

    private InteractionProbe() {}

    public static void run() throws ReflectiveOperationException {
        if (!Boolean.getBoolean("catlands.fixture.interactions")) throw new IllegalStateException("Probe disabled");
        WorldServer world = DimensionManager.getWorld(TestMod.DIMENSION);
        if (world == null || world == DimensionManager.getWorld(0) || world.captureBlockSnapshots
                || world.restoringBlockSnapshots || !world.capturedBlockSnapshots.isEmpty()) {
            throw new IllegalStateException("The isolated test world must be loaded and idle");
        }
        BlockSnapshot support = empty(world, 248);
        BlockSnapshot target = empty(world, 249);
        FakePlayer actor = new FakePlayer(world, ACTOR);
        EntityPig victim = new EntityPig(world);
        PlayerInteractionManager manager = (PlayerInteractionManager) findField(EntityPlayerMP.class,
                "interactionManager", "field_71134_c").get(actor);
        Method position = findMethod(Entity.class, "setPosition", "func_70107_b", double.class, double.class, double.class);
        position.invoke(actor, 8.5, 249.0, 10.5);
        position.invoke(victim, 9.5, 249.0, 10.5);
        Method getHealth = findMethod(EntityLivingBase.class, "getHealth", "func_110143_aJ");
        float health = (float) getHealth.invoke(victim);
        Block stone = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft", "stone"));
        IBlockState state = (IBlockState) findMethod(Block.class, "getDefaultState", "func_176223_P").invoke(stone);
        ItemStack stack = new ItemStack(stone, 2);
        findMethod(EntityLivingBase.class, "setHeldItem", "func_184611_a", EnumHand.class, ItemStack.class)
                .invoke(actor, EnumHand.MAIN_HAND, stack);
        Method setBlock = findMethod(World.class, "setBlockState", "func_180501_a", BlockPos.class, IBlockState.class, int.class);
        try {
            if (!(boolean) setBlock.invoke(world, support.getPos(), state, 2)) throw new IllegalStateException("No support block");
            boolean broken = (boolean) findMethod(PlayerInteractionManager.class, "tryHarvestBlock", "func_180237_b", BlockPos.class)
                    .invoke(manager, support.getPos());
            TestMod.verify("interaction.break", !broken && support.getCurrentBlock().equals(state));
            if (broken) setBlock.invoke(world, support.getPos(), state, 2);

            Object result = findMethod(PlayerInteractionManager.class, "processRightClickBlock", "func_187251_a",
                    EntityPlayer.class, World.class, ItemStack.class, EnumHand.class, BlockPos.class, EnumFacing.class,
                    float.class, float.class, float.class).invoke(manager, actor, world, stack, EnumHand.MAIN_HAND,
                    support.getPos(), EnumFacing.UP, 0.5f, 1.0f, 0.5f);
            Object held = findMethod(EntityLivingBase.class, "getHeldItemMainhand", "func_184614_ca").invoke(actor);
            TestMod.verify("interaction.place", result == EnumActionResult.FAIL && unchanged(target)
                    && support.getCurrentBlock().equals(state) && held == stack
                    && (int) findMethod(ItemStack.class, "getCount", "func_190916_E").invoke(held) == 2);

            boolean hurt = (boolean) findMethod(EntityLivingBase.class, "attackEntityFrom", "func_70097_a",
                    DamageSource.class, float.class).invoke(victim, new EntityDamageSource("player", actor), 3.0f);
            TestMod.verify("interaction.damage", !hurt && (float) getHealth.invoke(victim) == health);
        } finally {
            // The probe refuses to start with any existing capture. Do not leave one active if a listener threw.
            boolean clean = !world.captureBlockSnapshots && !world.restoringBlockSnapshots && world.capturedBlockSnapshots.isEmpty();
            world.captureBlockSnapshots = false;
            world.restoringBlockSnapshots = false;
            world.capturedBlockSnapshots.clear();
            try {
                if (!unchanged(target)) target.restore(true, false);
            } finally {
                support.restore(true, false);
            }
            findMethod(EntityLivingBase.class, "setHealth", "func_70606_j", float.class).invoke(victim, health);
            TestMod.verify("interaction.restore", clean && unchanged(target) && unchanged(support)
                    && (float) getHealth.invoke(victim) == health);
        }
    }

    private static BlockSnapshot empty(WorldServer world, int y) {
        BlockSnapshot snapshot = BlockSnapshot.getBlockSnapshot(world, new BlockPos(8, y, 8));
        if (snapshot.getDimId() != TestMod.DIMENSION || snapshot.getNbt() != null
                || !new ResourceLocation("minecraft", "air").equals(snapshot.getRegistryName())) {
            throw new IllegalStateException("Expected empty probe space in DIM72 at 8," + y + ",8");
        }
        return snapshot;
    }

    private static boolean unchanged(BlockSnapshot snapshot) {
        return snapshot.getCurrentBlock().equals(snapshot.getReplacedBlock());
    }
}
