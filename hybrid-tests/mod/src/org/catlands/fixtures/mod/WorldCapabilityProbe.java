package org.catlands.fixtures.mod;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import static net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod;

/** Exercise the real per-world dispatcher and save handler, across two server processes. */
public final class WorldCapabilityProbe {
    private static final ResourceLocation KEY = new ResourceLocation(TestMod.ID, "world_marker");
    private static final Method SET = findMethod(NBTTagCompound.class, "setString", "func_74778_a", String.class, String.class);
    private static final Method GET = findMethod(NBTTagCompound.class, "getString", "func_74779_i", String.class);
    @CapabilityInject(Marker.class)
    private static Capability<Marker> capability;

    private final boolean restore = Boolean.getBoolean("catlands.fixture.restoreCapabilities");
    private final Map<World, Marker> attached = new IdentityHashMap<>();
    private final Map<Integer, Marker> loaded = new LinkedHashMap<>();

    WorldCapabilityProbe() {
        CapabilityManager.INSTANCE.register(Marker.class, new Capability.IStorage<Marker>() {
            @Override
            public NBTBase writeNBT(Capability<Marker> cap, Marker value, EnumFacing side) {
                return value.serializeNBT();
            }

            @Override
            public void readNBT(Capability<Marker> cap, Marker value, EnumFacing side, NBTBase tag) {
                value.deserializeNBT((NBTTagCompound) tag);
            }
        }, Marker::new);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void attach(AttachCapabilitiesEvent<World> event) {
        if (!(event.getObject() instanceof WorldServer)) return;
        // Always supply a fresh provider: reusing one would mask a second init discarding loaded NBT.
        Marker marker = new Marker();
        Marker previous = attached.put(event.getObject(), marker);
        if (previous != null) marker.attachments += previous.attachments;
        event.addCapability(KEY, marker);
    }

    void check(int dimension, WorldServer world) {
        Marker marker = world != null && capability != null && world.hasCapability(capability, null)
                ? world.getCapability(capability, null) : null;
        TestMod.verify("mod.capability.attach." + dimension, marker != null && marker == attached.get(world)
                && marker.attachments == 1 && !loaded.containsValue(marker));
        loaded.put(dimension, marker);
        if (marker != null) TestMod.LOG.info("World capability {}: attachments={}, reads={}, value={}",
                dimension, marker.attachments, marker.reads, marker.value);
        if (restore) {
            TestMod.verify("mod.capability.restore." + dimension, marker != null && marker.reads == 1
                    && expected(dimension).equals(marker.value));
        } else if (marker != null) {
            marker.value = expected(dimension);
        }
    }

    void checkSaved() {
        loaded.forEach((dimension, marker) -> TestMod.verify("mod.capability.save." + dimension,
                marker != null && expected(dimension).equals(marker.serialized) && (restore || marker.reads == 0)));
        loaded.clear();
        attached.clear();
    }

    private static String expected(int dimension) {
        return TestMod.ID + ":dimension/" + dimension;
    }

    private static final class Marker implements ICapabilitySerializable<NBTTagCompound> {
        int attachments = 1;
        int reads;
        String value;
        String serialized;

        @Override
        public boolean hasCapability(Capability<?> requested, EnumFacing side) {
            return requested == capability;
        }

        @Override
        public <T> T getCapability(Capability<T> requested, EnumFacing side) {
            return requested == capability ? capability.cast(this) : null;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            if (value != null) {
                try {
                    SET.invoke(tag, "marker", value);
                    serialized = value;
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException(ex);
                }
            }
            return tag;
        }

        @Override
        public void deserializeNBT(NBTTagCompound tag) {
            try {
                value = (String) GET.invoke(tag, "marker");
                reads++;
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }
}
