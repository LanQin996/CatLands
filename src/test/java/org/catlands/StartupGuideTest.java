package org.catlands;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StartupGuideTest {
    @Test void showsTheListenerRatherThanInventingAPublicAddress() {
        assertEquals("*:25565", StartupGuide.endpoint("", 25565));
        assertEquals("127.0.0.1:25610", StartupGuide.endpoint("127.0.0.1", 25610));
        assertEquals("[::1]:25565", StartupGuide.endpoint("::1", 25565));
        assertEquals("[::]:25565", StartupGuide.endpoint("[::]", 25565));
    }
}
