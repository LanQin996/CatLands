package catserver.server.remapper;

import catserver.server.CatServer;
import net.md_5.specialsource.JarMapping;
import net.md_5.specialsource.transformer.MavenShade;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.HashMap;
import java.util.Map;

public class MappingLoader {
    private static final String org_bukkit_craftbukkit = "org/bukkit/craftbukkit";
    private static final JarMapping globalJarMapping = new JarMapping();

    static {
        initGlobalMapping();
    }

    private static void initGlobalMapping() {
        try {
            globalJarMapping.packages.put(org_bukkit_craftbukkit + "/libs/com/google/gson", "com/google/gson");
            globalJarMapping.packages.put(org_bukkit_craftbukkit + "/libs/it/unimi/dsi/fastutil", "it/unimi/dsi/fastutil");
            globalJarMapping.packages.put(org_bukkit_craftbukkit + "/libs/joptsimple", "joptsimple");
            // CatLands keeps the actual CLI outside the versioned CraftBukkit implementation package.
            String versionedMain = org_bukkit_craftbukkit + "/" + CatServer.getNativeVersion() + "/Main";
            globalJarMapping.classes.put(versionedMain, org_bukkit_craftbukkit + "/Main");
            globalJarMapping.classes.put(versionedMain + "$1", org_bukkit_craftbukkit + "/Main$1");
            globalJarMapping.methods.put("org/bukkit/Bukkit/getOnlinePlayers ()[Lorg/bukkit/entity/Player;", "getOnlinePlayers_Array");
            globalJarMapping.methods.put("org/bukkit/Server/getOnlinePlayers ()[Lorg/bukkit/entity/Player;", "getOnlinePlayers_Array");

            loadNmsMappings(globalJarMapping, CatServer.getNativeVersion());

            // Outlands supplies the SRG -> MCP table only on development runs. Production uses SRG.
            String table = System.getProperty("net.minecraftforge.gradle.GradleStart.srg.srg-mcp");
            if (table != null) applyDevelopmentNames(globalJarMapping, Path.of(table));
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static void loadNmsMappings(JarMapping jarMapping, String obfVersion) throws IOException {
        Map<String, String> relocations = new HashMap<String, String>();
        relocations.put("net.minecraft.server", "net.minecraft.server." + obfVersion);

        String path = "mappings/" + obfVersion + "/cb2srg.srg";
        try (var input = Objects.requireNonNull(MappingLoader.class.getClassLoader().getResourceAsStream(path), path);
             var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            jarMapping.loadMappings(reader, new MavenShade(relocations), null, false);
        }
    }

    private static void applyDevelopmentNames(JarMapping mapping, Path table) throws IOException {
        Map<String, String> members = new HashMap<>();
        try (var lines = Files.lines(table)) {
            lines.filter(line -> line.startsWith("\tfield_") || line.startsWith("\tfunc_"))
                    .map(line -> line.trim().split(" +"))
                    .forEach(parts -> members.put(parts[0], parts[parts.length - 1]));
        }
        if (members.isEmpty()) throw new IOException("Invalid Outlands SRG mapping: " + table);
        mapping.fields.replaceAll((key, value) -> members.getOrDefault(value, value));
        mapping.methods.replaceAll((key, value) -> members.getOrDefault(value, value));
    }

    public static JarMapping loadMapping() {
        // The inheritance provider is specific to one plugin, never share it across loaders.
        JarMapping mapping = new JarMapping();
        mapping.packages.putAll(globalJarMapping.packages);
        mapping.classes.putAll(globalJarMapping.classes);
        mapping.fields.putAll(globalJarMapping.fields);
        mapping.methods.putAll(globalJarMapping.methods);
        return mapping;
    }
}
