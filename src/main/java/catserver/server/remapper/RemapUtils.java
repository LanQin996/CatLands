package catserver.server.remapper;

import catserver.server.CatServer;
import net.md_5.specialsource.JarRemapper;
import org.apache.commons.lang3.StringUtils;
import org.objectweb.asm.Type;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;

public class RemapUtils {

    // Different plugins may declare the same name with unrelated parent types.
    private static final ClassValue<Boolean> inheritsMinecraftType = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type.getName().startsWith("net.minecraft.")) return true;
            for (Class<?> parent : type.getInterfaces()) {
                if (get(parent)) return true;
            }
            return type.getSuperclass() != null && get(type.getSuperclass());
        }
    };

    // Classes
    public static String reverseMapExternal(Class<?> name) {
        return reverseMap(name).replace('/', '.');
    }

    public static String reverseMap(Class<?> name) {
        return reverseMap(Type.getInternalName(name));
    }

    public static String reverseMap(String check) {
        return ReflectionTransformer.classReverseMapping.getOrDefault(check, check);
    }

    // Methods
    public static String mapMethod(Class<?> inst, String name, Class<?>... parameterTypes) {
        String result = mapMethodInternal(inst, name, parameterTypes);
        if (result != null) {
            return result;
        }
        return name;
    }

    /**
     * Recursive method for finding a method from superclasses/interfaces
     */
    public static String mapMethodInternal(Class<?> inst, String name, Class<?>... parameterTypes) {
        String match = reverseMap(inst) + "/" + name;

        int count = parameterTypes == null ? 0 : parameterTypes.length;
        candidates: for (String value : ReflectionTransformer.methodFastMapping.get(match)) {
            String signature = value.substring(value.indexOf('('));
            Type[] args = Type.getArgumentTypes(ReflectionTransformer.remapper.mapMethodDesc(signature));
            if (args.length != count) continue;
            for (int i = 0; i < count; i++) {
                // Arrays of NMS classes contain a mapped component descriptor.
                if (parameterTypes[i] == null || !args[i].equals(Type.getType(parameterTypes[i]))) continue candidates;
            }
            return ReflectionTransformer.jarMapping.methods.get(value);
        }

        // Search superclass
        Class<?> superClass = inst.getSuperclass();
        if (superClass != null) {
            String superMethodName = mapMethodInternal(superClass, name, parameterTypes);
            if (superMethodName != null) return superMethodName;
        }

        // Search interfaces
        for (Class<?> interfaceClass : inst.getInterfaces()) {
            String superMethodName = mapMethodInternal(interfaceClass, name, parameterTypes);
            if (superMethodName != null) return superMethodName;
        }

        return null;
    }

    public static String mapFieldName(Class<?> inst, String name) {
        String key = reverseMap(inst) + "/" + name;
        String mapped = ReflectionTransformer.jarMapping.fields.get(key);
        if (mapped == null) {
            Class<?> superClass = inst.getSuperclass();
            if (superClass != null) {
                mapped = mapFieldName(superClass, name);
            }
        }
        return mapped != null ? mapped : name;
    }

    public static final String NMS_PREFIX = "net/minecraft/server/";
    public static final String NMS_VERSION = CatServer.getNativeVersion();

    public static String fixPackageAndMapClass(String className) {
        String remapped = JarRemapper.mapTypeName(className, ReflectionTransformer.jarMapping.packages, ReflectionTransformer.jarMapping.classes, className);
        if (remapped.equals(className) && className.startsWith(NMS_PREFIX)
                && className.indexOf('/', NMS_PREFIX.length()) < 0) {
            // Only alias direct, unversioned NMS names; leave real Forge subpackages alone.
            String legacy = NMS_PREFIX + NMS_VERSION + "/" + className.substring(NMS_PREFIX.length());
            return ReflectionTransformer.jarMapping.classes.getOrDefault(legacy, className);
        }
        return remapped;
    }

    public static String reverseFiled(Field field) {
        String name = field.getName();
        String match = reverseMap(field.getDeclaringClass()) + "/";

        Collection<String> colls = ReflectionTransformer.fieldReverseMapping.get(name);

        for (String value : colls) {
            if (value.startsWith(match)) {
                String[] matched = value.split("\\/");
                String rtr =  matched[matched.length - 1];
                return rtr;
            }
        }

        return name;
    }

    public static String reverseMethodName(Method method) {
        String name = method.getName();
        String match = reverseMap(method.getDeclaringClass()) + "/";

        String descriptor = Type.getMethodDescriptor(method);
        for (String value : ReflectionTransformer.methodReverseMapping.get(name)) {
            if (value.startsWith(match) && descriptor.equals(
                    ReflectionTransformer.remapper.mapMethodDesc(value.substring(value.indexOf('('))))) {
                return value.substring(match.length(), value.indexOf(' '));
            }
        }
        return name;
    }

    public static boolean isNeedRemapClass(Class<?> clazz, boolean checkSuperClass) {
        return checkSuperClass ? inheritsMinecraftType.get(clazz) : clazz.getName().startsWith("net.minecraft.");
    }

    public static String fixSimpleName(String originSimpleName, String remappedSimpleName) {
        if (remappedSimpleName.contains("$")) {
            String[] originSplit = originSimpleName.split("\\$");
            String[] remappedSplit = remappedSimpleName.split("\\$");
            int length = remappedSplit.length - originSplit.length;
            if (length > 0) {
                String[] fixedSplit = new String[originSplit.length];
                System.arraycopy(remappedSplit, length, fixedSplit, 0, fixedSplit.length);
                return StringUtils.join(fixedSplit, "$");
            }
        }
        return remappedSimpleName;
    }
}
