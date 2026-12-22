package org.catlands.plugins;

import catserver.server.remapper.ReflectionTransformer;
import org.bukkit.Server;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.craftbukkit.v1_12_R1.scheduler.CraftScheduler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.SimplePluginManager;
import org.bukkit.plugin.SimpleServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.java.JavaPluginLoader;
import org.bukkit.plugin.messaging.StandardMessenger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

@ResourceLock(Resources.SYSTEM_PROPERTIES)
class PluginLifecycleTest {
    @TempDir Path directory;
    private final CraftScheduler scheduler = new CraftScheduler();
    private final StandardMessenger messenger = new StandardMessenger();
    private final SimpleServicesManager services = new SimpleServicesManager();
    private final List<Throwable> errors = new ArrayList<>();
    private SimplePluginManager manager;
    private Plugin observer;

    public static final class Probe extends JavaPlugin implements Listener {
        public final List<String> events = new ArrayList<>();

        @Override public void onEnable() {
            var plugins = getServer().getPluginManager();
            plugins.registerEvent(PluginEnableEvent.class, this, EventPriority.NORMAL,
                    (listener, event) -> events.add(((PluginEnableEvent) event).getPlugin().getName()), this);
            if (getName().equals("Observer")) return;
            getServer().getScheduler().runTask(this, () -> events.add("ran"));
            getServer().getMessenger().registerOutgoingPluginChannel(this, "fixture");
            events.add("registered");
            if (getName().equals("Broken")) throw new IllegalStateException("fixture enable failure");
            plugins.disablePlugin(this);
        }

        @Override public void onDisable() {
            events.add("disabled");
        }
    }

    @BeforeEach void setUp() throws Exception {
        ReflectionTransformer.init();
        var logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setFilter(record -> {
            if (record.getThrown() != null) errors.add(record.getThrown());
            return true;
        });
        Server server = (Server) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Server.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPluginManager" -> manager;
                    case "getScheduler" -> scheduler;
                    case "getMessenger" -> messenger;
                    case "getServicesManager" -> services;
                    case "getLogger" -> logger;
                    case "isPrimaryThread" -> true;
                    default -> throw new AssertionError(method);
                });
        manager = new SimplePluginManager(server, new SimpleCommandMap(server));
        manager.registerInterface(JavaPluginLoader.class);
        observer = enable("Observer");
        assertTrue(observer.isEnabled());
        assertEquals(List.of("Observer"), events(observer));
    }

    @AfterEach void stop() {
        if (manager != null) manager.disablePlugins();
        scheduler.shutdown();
    }

    @Test void failedAndSelfDisabledPluginsDoNotPublishEnableOrLeaveRegistrations() throws Exception {
        int tick = 0;
        for (String name : List.of("Broken", "SelfDisabling")) {
            Plugin plugin = enable(name);
            assertFalse(plugin.isEnabled());
            assertEquals(List.of("Observer"), events(observer));
            assertTrue(HandlerList.getRegisteredListeners(plugin).isEmpty());
            assertFalse(messenger.isOutgoingChannelRegistered(plugin, "fixture"));
            assertTrue(scheduler.getPendingTasks().isEmpty());
            scheduler.mainThreadHeartbeat(++tick);
            assertEquals(List.of("registered", "disabled"), events(plugin));
        }
        assertEquals(1, errors.size(), errors::toString);
        assertEquals("fixture enable failure", errors.getFirst().getMessage());
    }

    @Test void synchronousResubmissionYieldsToTheNextTick() {
        var calls = new ArrayList<String>();
        scheduler.runTask(observer, new Runnable() {
            @Override public void run() {
                calls.add("batch");
                if (calls.size() < 3) scheduler.runTask(observer, this);
            }
        });
        for (int tick = 1; tick <= 3; tick++) {
            scheduler.mainThreadHeartbeat(tick);
            assertEquals(tick, calls.size());
        }
    }

    @Test void shortTimerRunsOncePerTickUntilCancelledById() {
        var calls = new ArrayList<String>();
        scheduler.runTask(observer, () -> {
            int id = scheduler.runTaskTimer(observer, () -> calls.add("timer"), 0, 1).getTaskId();
            scheduler.runTaskLater(observer, () -> scheduler.cancelTask(id), 2);
        });
        scheduler.mainThreadHeartbeat(1);
        assertTrue(calls.isEmpty());
        scheduler.mainThreadHeartbeat(2);
        assertEquals(1, calls.size());
        scheduler.mainThreadHeartbeat(3);
        scheduler.mainThreadHeartbeat(4);
        assertEquals(2, calls.size());
        assertTrue(scheduler.getPendingTasks().isEmpty());
    }

    @Test void cancellingPendingTasksDoesNotCancelNewAsyncWork() throws Exception {
        var calls = new ArrayList<String>();
        var async = new CountDownLatch(1);
        scheduler.runTask(observer, () -> {
            scheduler.cancelTasks(observer);
            scheduler.runTaskAsynchronously(observer, async::countDown);
        });
        scheduler.runTaskTimer(observer, () -> calls.add("cancelled"), 0, 1);
        scheduler.mainThreadHeartbeat(1);
        scheduler.mainThreadHeartbeat(2);
        assertTrue(async.await(5, TimeUnit.SECONDS));
        assertTrue(calls.isEmpty());
    }

    private static List<?> events(Plugin plugin) throws ReflectiveOperationException {
        return (List<?>) plugin.getClass().getField("events").get(plugin);
    }

    private Plugin enable(String name) throws Exception {
        // Give each fixture its own main class so the plugin loader, not the test loader, defines it.
        String main = "fixture/" + name;
        String original = Type.getInternalName(Probe.class);
        var node = new ClassNode();
        try (var input = Probe.class.getResourceAsStream("/" + original + ".class")) {
            new ClassReader(input).accept(new ClassRemapper(node, new SimpleRemapper(Opcodes.ASM9, original, main)), 0);
        }
        node.nestHostClass = null;
        node.innerClasses.removeIf(inner -> inner.name.equals(main));
        var writer = new ClassWriter(0);
        node.accept(writer);
        Path jar = directory.resolve(name + ".jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("plugin.yml"));
            out.write(("name: " + name + "\nversion: 1.0\nmain: fixture." + name + "\n").getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new JarEntry(main + ".class"));
            out.write(writer.toByteArray());
        }
        var plugin = manager.loadPlugin(jar.toFile());
        manager.enablePlugin(plugin);
        return plugin;
    }
}
