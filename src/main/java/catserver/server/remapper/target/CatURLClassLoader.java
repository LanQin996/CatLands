package catserver.server.remapper.target;

import catserver.server.remapper.*;
import net.md_5.specialsource.JarMapping;
import net.md_5.specialsource.provider.ClassLoaderProvider;
import net.md_5.specialsource.provider.JointProvider;
import net.md_5.specialsource.repo.RuntimeRepo;

import org.catlands.compat.PluginClassData;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLStreamHandlerFactory;

public class CatURLClassLoader extends URLClassLoader
{
    private final JarMapping jarMapping;
    private final CatServerRemapper remapper;
    private final ClassLoader gameLoader = CatURLClassLoader.class.getClassLoader();

    {
        this.jarMapping = MappingLoader.loadMapping();
        final JointProvider provider = new JointProvider();
        provider.add(new ClassInheritanceProvider());
        provider.add(new ClassLoaderProvider(this));
        this.jarMapping.setFallbackInheritanceProvider(provider);
        this.remapper = new CatServerRemapper(this.jarMapping);
    }

    public CatURLClassLoader(final URL[] urls, final ClassLoader parent) {
        super(urls, parent);
    }

    public CatURLClassLoader(final URL[] urls) {
        super(urls);
    }

    public CatURLClassLoader(final URL[] urls, final ClassLoader parent, final URLStreamHandlerFactory factory) {
        super(urls, parent, factory);
    }

    public CatURLClassLoader(String name, URL[] urls, ClassLoader parent) {
        super(name, urls, parent);
    }

    public CatURLClassLoader(String name, URL[] urls, ClassLoader parent, URLStreamHandlerFactory factory) {
        super(name, urls, parent, factory);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if (RemapRules.isNMSPackage(name)) {
            String mapped = jarMapping.classes.getOrDefault(name.replace('.', '/'), name);
            return gameLoader.loadClass(mapped.replace('/', '.'));
        }
        String path = name.replace('.', '/').concat(".class");
        URL resource = findResource(path);
        if (resource == null) return gameLoader.loadClass(name);
        try {
            PluginClassData data = PluginClassData.read(resource, path);
            byte[] bytecode = remapper.remapClassFile(data.bytes(), RuntimeRepo.getInstance());
            bytecode = ReflectionTransformer.transform(bytecode);
            data.ensurePackage(this, name, this::definePackage);
            return defineClass(name, bytecode, 0, bytecode.length, data.source());
        } catch (SecurityException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new ClassNotFoundException("Failed to remap class " + name, e);
        }
    }
}
