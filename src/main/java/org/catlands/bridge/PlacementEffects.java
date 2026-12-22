package org.catlands.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Effects belonging to a single onItemUse call, not to a shared Item singleton. */
public final class PlacementEffects {
    private static final ScopedValue<PlacementEffects> ACTIVE = ScopedValue.newInstance();
    private final List<Runnable> pending = new ArrayList<>();

    public <T> T capture(Supplier<T> use) {
        return ScopedValue.where(ACTIVE, this).call(use::get);
    }

    /** Direct item calls (outside ForgeHooks) still need normal vanilla feedback. */
    public static void afterPlacement(Runnable effect) {
        if (ACTIVE.isBound()) ACTIVE.get().pending.add(effect);
        else effect.run();
    }

    public void commit() {
        pending.forEach(Runnable::run);
        pending.clear();
    }
}
