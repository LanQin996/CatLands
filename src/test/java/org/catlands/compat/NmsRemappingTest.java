package org.catlands.compat;

import net.md_5.specialsource.JarRemapper;
import net.minecraft.nbt.NBTTagCompound;
import org.bukkit.Server;
import org.bukkit.plugin.InvalidPluginException;
import org.bukkit.plugin.PluginLoader;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise a real JavaPluginLoader, not just the names returned by a mapping table. */
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class NmsRemappingTest {
    private static final String TABLE = "net.minecraftforge.gradle.GradleStart.srg.srg-mcp";
    private static final String NBT = "net/minecraft/nbt/NBTTagCompound";
    private static final String LEGACY = "net.minecraft.server.v1_12_R1.NBTTagCompound";
    private static final String PLUGIN = "fixture/NmsPlugin";

    @TempDir Path directory;

    public static final class Probe extends JavaPlugin {
        public List<?> exercise() throws Throwable {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("name", "direct");
            String value = tag.getString("name");
            Class<?> type = Class.forName(LEGACY);
            type.getDeclaredMethod("setString", String.class, String.class).invoke(tag, "name", "reflect");
            var getter = type.getMethod("getString", String.class);
            type.getMethod("setInt", String.class, int.class).invoke(tag, "number", 37);
            var handle = MethodHandles.lookup().findVirtual(type, "getInt", MethodType.methodType(int.class, String.class));
            ClassLoader loader = getClass().getClassLoader();
            MethodType signature = MethodType.fromMethodDescriptorString(
                    "([Lnet/minecraft/server/v1_12_R1/NBTTagCompound;)V", loader);
            MethodType unversioned = MethodType.fromMethodDescriptorString("()Lnet/minecraft/server/NBTTagCompound;", loader);
            return List.of(value, getter.invoke(tag, "name"), getter.getName(), type.getDeclaredField("map").getName(),
                    handle.invoke(tag, "number"), loader.loadClass(LEGACY) == type,
                    Class.forName("[[L" + LEGACY + ";") == type.arrayType().arrayType(),
                    Class.forName(type.getModule(), LEGACY) == type, unversioned.returnType() == type,
                    signature.parameterType(0) == type.arrayType(), getClass().getPackage().getImplementationVersion());
        }

        public static String external() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("name", "external");
            return tag.getString("name");
        }

        public String fromDirectory(URL directory) throws Exception {
            try (var child = new URLClassLoader("probe", new URL[]{directory}, getClass().getClassLoader())) {
                Class<?> helper = child.loadClass("external.Helper");
                return child.getName() + ":" + helper.getMethod("external").invoke(null);
            }
        }
    }

    public static final class NamedLoader extends ClassLoader {
        public NamedLoader() {
            super("custom", NamedLoader.class.getClassLoader());
        }

        public Class<?> slice(byte[] data) {
            return defineClass(null, data, 2, data.length - 4);
        }

        public Class<?> buffer(ByteBuffer data) {
            return defineClass(null, data, null);
        }
    }

    @Test void mcpDevelopmentNames() throws Exception {
        Path table = directory.resolve("srg2mcp.tsrg");
        Files.writeString(table, """
                net/minecraft/nbt/NBTTagCompound net/minecraft/nbt/NBTTagCompound
                \tfield_74784_a tagMap
                \tfunc_74778_a (Ljava/lang/String;Ljava/lang/String;)V setString
                \tfunc_74779_i (Ljava/lang/String;)Ljava/lang/String; getString
                \tfunc_74768_a (Ljava/lang/String;I)V setInteger
                \tfunc_74762_e (Ljava/lang/String;)I getInteger
                """);
        roundTrip(table);
    }

    @Test void srgReleaseNames() throws Exception {
        roundTrip(null);
    }

    @Test void inheritedEntityMethodsAreResolvedOnTheirDeclaringClass() throws Exception {
        var realm = newLoader(null).getClass().getClassLoader();
        var transformer = realm.loadClass("catserver.server.remapper.ReflectionTransformer");
        var remapper = (JarRemapper) transformer.getField("remapper").get(null);
        assertEquals("func_145782_y", remapper.mapMethodName("net/minecraft/server/v1_12_R1/EntityPlayer", "getId", "()I"));
    }

    private void roundTrip(Path table) throws Exception {
        PluginLoader loader = newLoader(table);
        Path jar = pluginJar(PLUGIN.replace('/', '.'));
        var plugin = loader.loadPlugin(jar.toFile());
        try (var owner = (URLClassLoader) plugin.getClass().getClassLoader()) {
            assertEquals("org.bukkit.plugin.java.PluginClassLoader", owner.getClass().getName());
            assertEquals(List.of("direct", "reflect", "getString", "map", 37, true, true, true, true, true, "probe-1"),
                    plugin.getClass().getMethod("exercise").invoke(plugin));
        }
        Files.delete(jar); // a retained JarURLConnection makes this fail on Windows
    }

    @Test void invalidPluginAlsoReleasesItsJar() throws Exception {
        PluginLoader loader = newLoader(null);
        Path jar = pluginJar("fixture.Missing");
        assertThrows(InvalidPluginException.class, () -> loader.loadPlugin(jar.toFile()));
        Files.delete(jar);
    }

    @Test void rejectedPluginCannotPublishItsClassToTheNextLoad() throws Exception {
        var loader = newLoader(null);
        String main = PLUGIN.replace('/', '.');
        var invalid = pluginJar(main, true);
        assertThrows(InvalidPluginException.class, () -> loader.loadPlugin(invalid.toFile()));
        Files.delete(invalid);
        var replacement = loader.loadPlugin(pluginJar(main).toFile());
        try (var owner = (URLClassLoader) replacement.getClass().getClassLoader()) {
            assertEquals(main, replacement.getClass().getName());
        }
    }

    @Test void namedLoadersRemapDirectoryAndBufferSlices() throws Exception {
        var loader = newLoader(null);
        var plugin = loader.loadPlugin(pluginJar(PLUGIN.replace('/', '.')).toFile());
        try (var owner = (URLClassLoader) plugin.getClass().getClassLoader()) {
            byte[] helper = pluginClass("external/Helper");
            Files.write(Files.createDirectories(directory.resolve("external")).resolve("Helper.class"), helper);
            assertEquals("probe:external", plugin.getClass().getMethod("fromDirectory", URL.class)
                    .invoke(plugin, directory.toUri().toURL()));

            Class<?> custom = owner.loadClass("fixture.NamedLoader");
            byte[] padded = new byte[helper.length + 4];
            System.arraycopy(helper, 0, padded, 2, helper.length);
            var direct = ByteBuffer.allocateDirect(padded.length).put(padded).position(2).limit(helper.length + 2);
            var heap = ByteBuffer.wrap(padded, 2, helper.length).slice();
            for (Object data : List.of(padded, direct, heap)) {
                Object instance = custom.getConstructor().newInstance();
                var method = data instanceof byte[] ? custom.getMethod("slice", byte[].class)
                        : custom.getMethod("buffer", ByteBuffer.class);
                var loaded = (Class<?>) method.invoke(instance, data);
                assertEquals("external", loaded.getMethod("external").invoke(null));
            }
            assertEquals(2, direct.position(), "the caller's buffer is not consumed");
        }
    }

    @Test void manifestClassPathUsesTheOwningArchiveAndRespectsSealedPackages() throws Exception {
        Path dependency = directory.resolve("library.jar");
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, "library-1");
        try (var out = new JarOutputStream(Files.newOutputStream(dependency), manifest)) {
            for (String name : List.of("external/Helper", "fixture/NotInMainJar")) {
                out.putNextEntry(new JarEntry(name + ".class"));
                out.write(pluginClass(name));
                out.closeEntry();
            }
        }
        var loader = newLoader(null);
        var plugin = loader.loadPlugin(pluginJar(PLUGIN.replace('/', '.')).toFile());
        try (var owner = (URLClassLoader) plugin.getClass().getClassLoader()) {
            var helper = owner.loadClass("external.Helper");
            assertEquals("external", helper.getMethod("external").invoke(null));
            assertEquals("library-1", helper.getPackage().getImplementationVersion());
            assertEquals(dependency.toUri().toURL(), helper.getProtectionDomain().getCodeSource().getLocation());
            assertThrows(SecurityException.class, () -> owner.loadClass("fixture.NotInMainJar"));
        }
        Files.delete(dependency);
    }

    private static byte[] pluginClass(String newName) throws IOException {
        return rename(Probe.class.getName(), Map.of(Type.getInternalName(Probe.class), newName,
                NBT, LEGACY.replace('.', '/')));
    }

    private Path pluginJar(String main) throws IOException {
        return pluginJar(main, false);
    }

    private Path pluginJar(String main, boolean invalidMain) throws IOException {
        Path jar = directory.resolve("plugin.jar");
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, "probe-1");
        if (Files.exists(directory.resolve("library.jar"))) {
            manifest.getMainAttributes().put(Attributes.Name.CLASS_PATH, "library.jar");
            manifest.getMainAttributes().put(Attributes.Name.SEALED, "true");
        }
        try (var out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            out.putNextEntry(new JarEntry("plugin.yml"));
            out.write(("name: Probe\nversion: 1.0\nmain: " + main + "\n").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new JarEntry(PLUGIN + ".class"));
            out.write(invalidMain ? rename(NamedLoader.class.getName(), Map.of(Type.getInternalName(NamedLoader.class), PLUGIN))
                    : pluginClass(PLUGIN));
            out.closeEntry();
            out.putNextEntry(new JarEntry("fixture/NamedLoader.class"));
            out.write(rename(NamedLoader.class.getName(), Map.of(Type.getInternalName(NamedLoader.class), "fixture/NamedLoader")));
            out.closeEntry();
        }
        return jar;
    }

    private static PluginLoader newLoader(Path table) throws Exception {
        // MappingLoader binds its namespace at startup. Isolate both copies from other tests.
        ClassLoader realm = new ServerRealm(table == null);
        String saved = System.getProperty(TABLE);
        try {
            if (table == null) System.clearProperty(TABLE);
            else System.setProperty(TABLE, table.toString());
            realm.loadClass("catserver.server.remapper.ReflectionTransformer").getMethod("init").invoke(null);
        } finally {
            if (saved == null) System.clearProperty(TABLE);
            else System.setProperty(TABLE, saved);
        }
        Server server = (Server) Proxy.newProxyInstance(realm, new Class<?>[] {Server.class}, (proxy, method, args) -> {
            if (method.getName().equals("getLogger")) return Logger.getLogger("NmsTest");
            throw new AssertionError("Unexpected server call: " + method);
        });
        return (PluginLoader) realm.loadClass("org.bukkit.plugin.java.JavaPluginLoader")
                .getConstructor(Server.class).newInstance(server);
    }

    /** Use the real Minecraft implementation, renaming the small subset under test as reobf does. */
    private static final class ServerRealm extends ClassLoader {
        private final boolean production;

        ServerRealm(boolean production) {
            super(NmsRemappingTest.class.getClassLoader());
            this.production = production;
        }

        @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            // NBTBase.getString() is protected: keep the entire runtime package in one loader.
            boolean nbt = production && name.startsWith("net.minecraft.nbt.");
            if (!nbt && !name.startsWith("catserver.server.remapper.") && !name.startsWith("org.bukkit.plugin.java."))
                return super.loadClass(name, resolve);
            Class<?> loaded = findLoadedClass(name);
            if (loaded == null) {
                try {
                    byte[] bytes = rename(name, nbt && name.equals(NBT.replace('/', '.')) ? Map.of(
                            NBT + ".tagMap", "field_74784_a",
                            NBT + ".setString(Ljava/lang/String;Ljava/lang/String;)V", "func_74778_a",
                            NBT + ".getString(Ljava/lang/String;)Ljava/lang/String;", "func_74779_i",
                            NBT + ".setInteger(Ljava/lang/String;I)V", "func_74768_a",
                            NBT + ".getInteger(Ljava/lang/String;)I", "func_74762_e") : Map.of());
                    loaded = defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
            if (resolve) resolveClass(loaded);
            return loaded;
        }
    }

    private static byte[] rename(String name, Map<String, String> mappings) throws IOException {
        try (var input = NmsRemappingTest.class.getResourceAsStream('/' + name.replace('.', '/') + ".class")) {
            assertNotNull(input, name);
            if (mappings.isEmpty()) return input.readAllBytes();
            var node = new ClassNode();
            new ClassReader(input).accept(new ClassRemapper(node, new SimpleRemapper(Opcodes.ASM9, mappings)), 0);
            if (name.startsWith(NmsRemappingTest.class.getName() + "$")) {
                // Publish the nested source fixture as a standalone plugin class.
                node.nestHostClass = null;
                node.innerClasses.removeIf(inner -> inner.name.equals(node.name));
            }
            var writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
    }
}
