package catserver.server.remapper;

import net.md_5.specialsource.provider.InheritanceProvider;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import org.objectweb.asm.ClassReader;

import java.io.InputStream;
import java.util.Collection;
import java.util.LinkedHashSet;

import static catserver.server.remapper.RemapUtils.reverseMap;

public class ClassInheritanceProvider implements InheritanceProvider {
    @Override
    public Collection<String> getParents(String className) {
        className = ReflectionTransformer.remapper.map(className);
        FMLDeobfuscatingRemapper mapper = FMLDeobfuscatingRemapper.INSTANCE;
        String obfName = mapper.unmap(className);
        ClassLoader loader = getClass().getClassLoader();
        InputStream stream = loader.getResourceAsStream(obfName + ".class");
        if (stream == null && !className.equals(obfName)) {
            // Foundation may expose only the patched, named entry.
            stream = loader.getResourceAsStream(className + ".class");
        }
        if (stream == null) return null;

        try (InputStream input = stream) {
            ClassReader reader = new ClassReader(input);
            // SpecialSource stops at the first match. Prefer the superclass over interfaces.
            Collection<String> parents = new LinkedHashSet<>();
            String parent = reader.getSuperName();
            if (parent != null && !parent.equals("java/lang/Object")) {
                parents.add(reverseMap(mapper.map(parent)));
            }
            for (String type : reader.getInterfaces()) {
                parents.add(reverseMap(mapper.map(type)));
            }
            return parents;
        } catch (java.io.IOException | IllegalArgumentException e) {
            // Let the next provider inspect the plugin's own classes.
            return null;
        }
    }
}
