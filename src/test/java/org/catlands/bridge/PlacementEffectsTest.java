package org.catlands.bridge;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlacementEffectsTest {
    @Test void cancellingAnOuterPlacementDoesNotLeakItsSoundToTheNextUse() {
        List<String> played = new ArrayList<>();
        var cancelled = new PlacementEffects();
        var approved = new PlacementEffects();
        cancelled.capture(() -> {
            PlacementEffects.afterPlacement(() -> played.add("cancelled"));
            approved.capture(() -> {
                PlacementEffects.afterPlacement(() -> played.add("approved"));
                return true;
            });
            PlacementEffects.afterPlacement(() -> played.add("still cancelled"));
            return false;
        });
        assertTrue(played.isEmpty());
        approved.commit();
        approved.commit();
        PlacementEffects.afterPlacement(() -> played.add("direct"));
        assertEquals(List.of("approved", "direct"), played);
    }

    @Test void thrownModCallbackUnbindsTheCapture() {
        var attempt = new PlacementEffects();
        List<String> played = new ArrayList<>();
        assertThrows(IllegalStateException.class, () -> attempt.capture(() -> {
            PlacementEffects.afterPlacement(() -> played.add("failed"));
            throw new IllegalStateException("fixture");
        }));
        PlacementEffects.afterPlacement(() -> played.add("outside"));
        assertEquals(List.of("outside"), played);
    }
}
