package catserver.server.remapper.target;

import catserver.server.remapper.CatServerRemapper;
import catserver.server.remapper.ClassInheritanceProvider;
import catserver.server.remapper.MappingLoader;
import catserver.server.remapper.ReflectionTransformer;
import net.md_5.specialsource.JarMapping;
import net.md_5.specialsource.provider.ClassLoaderProvider;
import net.md_5.specialsource.provider.JointProvider;
import net.md_5.specialsource.repo.RuntimeRepo;

import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.Objects;

public class CatClassLoader extends ClassLoader {
    private JarMapping jarMapping;
    private CatServerRemapper remapper;

    {
        this.jarMapping = MappingLoader.loadMapping();
        final JointProvider provider = new JointProvider();
        provider.add(new ClassInheritanceProvider());
        provider.add(new ClassLoaderProvider(this));
        this.jarMapping.setFallbackInheritanceProvider(provider);
        this.remapper = new CatServerRemapper(this.jarMapping);
    }

    protected CatClassLoader() {
        super();
    }

    protected CatClassLoader(ClassLoader parent) {
        super(parent);
    }

    protected CatClassLoader(String name, ClassLoader parent) {
        super(name, parent);
    }

    public final Class<?> defineClassRemap(byte[] b, int off, int len) throws ClassFormatError {
        return defineClassRemap(null, b, off, len, null);
    }

    public final Class<?> defineClassRemap(String name, byte[] b, int off, int len) throws ClassFormatError {
        return defineClassRemap(name, b, off, len, null);
    }

    public final Class<?> defineClassRemap(String name, java.nio.ByteBuffer b, ProtectionDomain protectionDomain) throws ClassFormatError {
        byte[] bytes = new byte[b.remaining()];
        b.duplicate().get(bytes);
        return remappedFindClass(name, bytes, protectionDomain);
    }

    public final Class<?> defineClassRemap(String name, byte[] b, int off, int len, ProtectionDomain protectionDomain) throws ClassFormatError {
        Objects.checkFromIndexSize(off, len, b.length);
        byte[] bytes = off == 0 && len == b.length ? b : Arrays.copyOfRange(b, off, off + len);
        return remappedFindClass(name, bytes, protectionDomain);
    }

    private Class<?> remappedFindClass(String name, byte[] stream, ProtectionDomain protectionDomain) throws ClassFormatError {
        byte[] bytecode;
        try {
            bytecode = remapper.remapClassFile(stream, RuntimeRepo.getInstance());
            bytecode = ReflectionTransformer.transform(bytecode);
        } catch (RuntimeException e) {
            throw (ClassFormatError) new ClassFormatError("Failed to remap class " + name).initCause(e);
        }
        return defineClass(name, bytecode, 0, bytecode.length, protectionDomain);
    }
}
