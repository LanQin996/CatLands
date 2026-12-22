package org.catlands.fixtures.mod;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.server.permission.DefaultPermissionLevel;
import net.minecraftforge.server.permission.PermissionAPI;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

// Deliberately uses only constructors and Forge-added methods, never an MCP-only member name.
@Mod(modid = TestMod.ID, name = "CatLands Test Mod", version = "1.0.0", acceptedMinecraftVersions = "[1.12.2]")
@Mod.EventBusSubscriber(modid = TestMod.ID)
public final class TestMod {
    static final String ID = "catlandstest";
    static final int DIMENSION = 72;
    static final int[] DIMENSIONS = {0, -1, 1, DIMENSION};
    static final Logger LOG = LogManager.getLogger(ID);
    private static Item token;
    private WorldCapabilityProbe capabilities;
    private WorldLoadProbe worldLoad;

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        token = new Item().setRegistryName(ID, "token");
        event.getRegistry().register(token);
        if (Boolean.getBoolean("catlands.fixture.registry")) {
            // Both keys collapse to CATLANDSTEST_PROBEONE under the legacy Bukkit naming scheme.
            event.getRegistry().register(new Item().setRegistryName(ID, "probe-one"));
            event.getRegistry().register(new Item().setRegistryName(ID, "probeone"));
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // A second surface world, not a replacement for an existing dimension.
        if (DimensionManager.isDimensionRegistered(DIMENSION)) {
            throw new IllegalStateException("CLTEST FAIL mod.dimension: dimension 72 already in use");
        }
        DimensionManager.registerDimension(DIMENSION, DimensionManager.getProviderType(0));
        if (Boolean.getBoolean("catlands.fixture.capabilities")) capabilities = new WorldCapabilityProbe();
        if (Boolean.getBoolean("catlands.fixture.worldLoad")) worldLoad = new WorldLoadProbe();
    }

    @Mod.EventHandler
    public void starting(FMLServerStartingEvent event) {
        PermissionAPI.registerNode(ID + ".use", DefaultPermissionLevel.NONE, "CatLands permission probe");
        PermissionAPI.registerNode(ID + ".public", DefaultPermissionLevel.ALL, "CatLands public probe");
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (Loader.isModLoaded("biomesoplenty")) LOG.info("CLTEST PASS sample.bop");
        verify("mod.item", token != null && ForgeRegistries.ITEMS.getValue(new ResourceLocation(ID, "token")) == token);
        for (int dim : DIMENSIONS) {
            verify("mod.world." + dim, DimensionManager.getWorld(dim) != null);
            if (capabilities != null) capabilities.check(dim, DimensionManager.getWorld(dim));
            if (worldLoad != null) worldLoad.check(dim);
        }
        GameProfile probe = new GameProfile(UUID.fromString("c7c10d27-6bfc-4d48-9e91-ca8e881dbac4"), "CatLandsProbe");
        verify("mod.permissions", PermissionAPI.hasPermission(probe, ID + ".public", null)
                && !PermissionAPI.hasPermission(probe, ID + ".use", null));
    }

    @Mod.EventHandler
    public void stopped(FMLServerStoppedEvent event) {
        if (capabilities != null) capabilities.checkSaved();
        if (worldLoad != null) worldLoad.checkStopped();
        LOG.info("CLTEST PASS mod.stopped");
    }

    static void verify(String id, boolean result) {
        if (result) LOG.info("CLTEST PASS {}", id);
        else LOG.error("CLTEST FAIL {}", id);
    }
}
