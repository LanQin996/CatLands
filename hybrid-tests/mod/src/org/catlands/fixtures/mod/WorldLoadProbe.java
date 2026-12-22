package org.catlands.fixtures.mod;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Re-enter the startup world loop while the overworld's Forge load event is in progress. */
public final class WorldLoadProbe {
    private final Map<Integer, State> states = new HashMap<>();

    WorldLoadProbe() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void load(WorldEvent.Load event) {
        // The provider type is shared with the overworld. Match the actual registered instance.
        for (int id : TestMod.DIMENSIONS) {
            if (event.getWorld() != DimensionManager.getWorld(id)) continue;
            State state = states.computeIfAbsent(id, ignored -> new State());
            if (++state.loads != 1) return;
            state.world = event.getWorld();
            if (id == 0) {
                TestMod.verify("worldload.cold", DimensionManager.getWorld(TestMod.DIMENSION) == null);
                DimensionManager.initDimension(TestMod.DIMENSION);
                World first = DimensionManager.getWorld(TestMod.DIMENSION);
                DimensionManager.initDimension(TestMod.DIMENSION);
                State hot = states.get(TestMod.DIMENSION);
                TestMod.verify("worldload.repeat", first != null && hot != null && first == hot.world
                        && first == DimensionManager.getWorld(TestMod.DIMENSION));
            }
            return;
        }
    }

    @SubscribeEvent
    public void save(WorldEvent.Save event) {
        for (State state : states.values()) if (state.world == event.getWorld()) state.saved = true;
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload event) {
        for (State state : states.values()) if (state.world == event.getWorld()) state.unloads++;
    }

    void check(int id) {
        State state = states.get(id);
        TestMod.verify("worldload.forge." + id, state != null && state.loads == 1
                && state.world == DimensionManager.getWorld(id));
    }

    void checkStopped() {
        for (int id : TestMod.DIMENSIONS) {
            State state = states.get(id);
            TestMod.verify("worldload.shutdown." + id, state != null && state.loads == 1
                    && state.saved && state.unloads == 1);
        }
        states.clear();
    }

    private static final class State {
        World world;
        int loads;
        boolean saved;
        int unloads;
    }
}
