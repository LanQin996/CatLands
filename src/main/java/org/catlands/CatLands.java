package org.catlands;

import java.io.IOException;
import java.util.Objects;
import java.util.Properties;
import net.minecraftforge.common.ForgeVersion;
import net.minecraftforge.common.LoaderVersion;

/** Identity of the dedicated server, separate from the network-visible Forge/Outlands versions. */
public final class CatLands {
    public static final String NAME = "CatLands";
    public static final String VERSION = readVersion();

    private CatLands() {}

    private static String readVersion() {
        var properties = new Properties();
        try (var input = Objects.requireNonNull(CatLands.class.getResourceAsStream("/META-INF/catlands.properties"),
                "Missing CatLands metadata")) {
            properties.load(input);
            return Objects.requireNonNull(properties.getProperty("version"), "Missing CatLands version");
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static String description() {
        return NAME + " " + VERSION + " | Minecraft " + ForgeVersion.mcVersion
                + " | Outlands " + LoaderVersion.BUILD_VERSION + " | Forge " + ForgeVersion.getVersion()
                + " | Java " + Runtime.version().feature();
    }
}
