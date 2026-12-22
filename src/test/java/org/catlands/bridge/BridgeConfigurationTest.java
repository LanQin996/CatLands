package org.catlands.bridge;

import catserver.server.CatServerConfig;
import catserver.server.permission.BukkitForgePermissionHandler;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraftforge.server.permission.DefaultPermissionLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BridgeConfigurationTest {
    @Test void preInitCanRegisterPermissionsBeforeCraftServerExists() {
        var handler = new BukkitForgePermissionHandler();
        var profile = new GameProfile(UUID.randomUUID(), "BridgeTest");
        handler.registerNode("catlandstest.early", DefaultPermissionLevel.ALL, "Available during startup");
        assertTrue(handler.hasPermission(profile, "catlandstest.early", null));
        assertFalse(handler.hasPermission(profile, "catlandstest.unknown", null));
        assertEquals("Available during startup", handler.getNodeDescription("catlandstest.early"));
        assertThrows(UnsupportedOperationException.class, () -> handler.getRegisteredNodes().clear());
    }

    @Test void invalidYamlIsNotReplacedWithDefaults(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("catlands.yml");
        String broken = "permissions: [unfinished";
        Files.writeString(file, broken);
        var config = new CatServerConfig(file.toString());
        assertThrows(IllegalStateException.class, config::loadConfig);
        assertEquals(broken, Files.readString(file));
    }
}
