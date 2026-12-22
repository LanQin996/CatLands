package catserver.server.utils;

import catserver.server.CatServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import org.spigotmc.AsyncCatcher;


public class ServerUtils {
    public static void forceSaveWorlds() {
        CatServer.log.info("Force save worlds:");
        boolean oldAsyncCatcher = AsyncCatcher.enabled;
        AsyncCatcher.enabled = false;

        try {
            CatServer.log.info("Force saving players..");
            MinecraftServer.getServerInst().getPlayerList().saveAllPlayerData();

            CatServer.log.info("Force saving chunks..");
            for (WorldServer worldServer : MinecraftServer.getServerInst().worldServerList) {
                try {
                    worldServer.saveAllChunks(true, null);
                    worldServer.flushToDisk();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        AsyncCatcher.enabled = oldAsyncCatcher;
        CatServer.log.info("Force save complete!");
    }
}
