package org.bukkit.plugin.java;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipFile;

import org.apache.commons.lang3.Validate;
import org.catlands.compat.PluginClassData;
import org.bukkit.plugin.InvalidPluginException;
import org.bukkit.plugin.PluginDescriptionFile;

import catserver.server.patcher.IPatcher;
import catserver.server.patcher.PatcherManager;
import catserver.server.remapper.*;

import net.md_5.specialsource.JarMapping;
import net.md_5.specialsource.provider.ClassLoaderProvider;
import net.md_5.specialsource.provider.JointProvider;
import net.md_5.specialsource.repo.RuntimeRepo;

/**
 * A ClassLoader for plugins, to allow shared classes across multiple plugins
 */
public /* CatServer - protected -> public */ final class PluginClassLoader extends URLClassLoader {
    private final JavaPluginLoader loader;
    private final Map<String, Class<?>> classes = new ConcurrentHashMap<>();
    private final PluginDescriptionFile description;
    private final File dataFolder;
    private final File file;
    private final JarFile jar;
    private final Manifest manifest;
    private final URL url;
    final JavaPlugin plugin;
    private JavaPlugin pluginInit;
    private IllegalStateException pluginState;

    private final ClassLoader gameLoader = PluginClassLoader.class.getClassLoader();
    private final CatServerRemapper remapper;
    private final JarMapping jarMapping;

    private final IPatcher patcher;

    PluginClassLoader(final JavaPluginLoader loader, final ClassLoader parent, final PluginDescriptionFile description, final File dataFolder, final File file) throws IOException, InvalidPluginException, MalformedURLException {
        super(new URL[] {file.toURI().toURL()}, parent);
        Validate.notNull(loader, "Loader cannot be null");

        this.loader = loader;
        this.description = description;
        this.dataFolder = dataFolder;
        this.file = file;
        this.url = file.toURI().toURL();
        this.jarMapping = MappingLoader.loadMapping();
        JointProvider provider = new JointProvider();
        provider.add(new ClassInheritanceProvider());
        provider.add(new ClassLoaderProvider(this));
        this.jarMapping.setFallbackInheritanceProvider(provider);
        this.remapper = new CatServerRemapper(jarMapping);
        this.patcher = PatcherManager.getPluginPatcher(description.getName());

        this.jar = new JarFile(file, true, ZipFile.OPEN_READ, JarFile.runtimeVersion());
        try {
            this.manifest = jar.getManifest();
            this.plugin = instantiate();
            // Don't expose partially initialized classes to other plugins or a corrected reload.
            classes.forEach(loader::setClass);
        } catch (IOException | InvalidPluginException | RuntimeException | Error failure) {
            try {
                close();
            } catch (IOException suppressed) {
                failure.addSuppressed(suppressed);
            }
            throw failure;
        }
    }

    private JavaPlugin instantiate() throws InvalidPluginException {
        try {
            Class<?> jarClass;
            try {
                jarClass = Class.forName(description.getMain(), true, this);
            } catch (ClassNotFoundException ex) {
                throw new InvalidPluginException("Cannot find main class `" + description.getMain() + "'", ex);
            }

            Class<? extends JavaPlugin> pluginClass;
            try {
                pluginClass = jarClass.asSubclass(JavaPlugin.class);
            } catch (ClassCastException ex) {
                throw new InvalidPluginException("main class `" + description.getMain() + "' does not extend JavaPlugin", ex);
            }

            return pluginClass.getConstructor().newInstance();
        } catch (NoSuchMethodException | IllegalAccessException ex) {
            throw new InvalidPluginException("No public constructor", ex);
        } catch (java.lang.reflect.InvocationTargetException ex) {
            throw new InvalidPluginException("Plugin constructor failed", ex.getCause());
        } catch (InstantiationException ex) {
            throw new InvalidPluginException("Abnormal plugin type", ex);
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        return findClass(name, true);
    }

    Class<?> findClass(String name, boolean checkGlobal) throws ClassNotFoundException {
        if (RemapRules.isNMSPackage(name)) {
            String remappedClass = jarMapping.classes.getOrDefault(name.replace(".", "/"), name);
            return gameLoader.loadClass(remappedClass.replace('/', '.'));
        }

        if (name.startsWith("org.bukkit.")) {
            throw new ClassNotFoundException(name);
        }

        synchronized (name.intern()) {
            Class<?> result = classes.get(name);
            if (result != null) return result;
            if (checkGlobal) {
                result = loader.getClassByName(name);
                if (result != null) return result;
            }
            result = remappedFindClass(name);
            if (result == null && checkGlobal) return gameLoader.loadClass(name);
            if (result == null) throw new ClassNotFoundException(name);

            // disablePlugin() unregisters everything in this map, so only own our local definitions.
            classes.put(name, result);
            if (plugin != null) loader.setClass(name, result);
            return result;
        }
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            jar.close();
        }
    }

    Set<String> getClasses() {
        return classes.keySet();
    }

    synchronized void initialize(JavaPlugin javaPlugin) {
        Validate.notNull(javaPlugin, "Initializing plugin cannot be null");
        Validate.isTrue(javaPlugin.getClass().getClassLoader() == this, "Cannot initialize plugin outside of this class loader");
        if (this.plugin != null || this.pluginInit != null) {
            throw new IllegalArgumentException("Plugin already initialized!", pluginState);
        }

        pluginState = new IllegalStateException("Initial initialization");
        this.pluginInit = javaPlugin;

        javaPlugin.init(loader, loader.server, description, dataFolder, file, this);
    }

    private Class<?> remappedFindClass(String name) throws ClassNotFoundException {
        String path = name.replace('.', '/').concat(".class");
        try {
            var entry = jar.getJarEntry(path);
            PluginClassData data;
            if (entry != null) {
                // Reuse the main archive instead of reopening the plugin jar for every class.
                data = PluginClassData.read(jar, entry, url, manifest);
            } else {
                if (manifest == null || !manifest.getMainAttributes().containsKey(Attributes.Name.CLASS_PATH)) return null;
                URL resource = findResource(path);
                if (resource == null) return null;
                data = PluginClassData.read(resource, path);
            }
            byte[] bytecode = remapper.remapClassFile(data.bytes(), RuntimeRepo.getInstance());
            if (patcher != null) bytecode = patcher.transform(name, bytecode);
            bytecode = ReflectionTransformer.transform(bytecode);
            data.ensurePackage(this, name, this::definePackage);
            return defineClass(name, bytecode, 0, bytecode.length, data.source());
        } catch (SecurityException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new ClassNotFoundException("Failed to remap class " + name, e);
        }
    }

    public PluginDescriptionFile getDescription() {
        return description;
    }
}
