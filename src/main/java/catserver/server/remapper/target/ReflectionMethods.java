package catserver.server.remapper.target;

import catserver.server.remapper.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

public class ReflectionMethods {

    private static final ConcurrentHashMap<Field, String> fieldGetNameCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Method, String> methodGetNameCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, String> simpleNameGetNameCache = new ConcurrentHashMap<>();

    // Class.forName
    public static Class<?> forName(String className) throws ClassNotFoundException {
        return forName(className, true, ReflectionUtils.pluginCaller());
    }

    public static Class<?> forName(String className, boolean initialize, ClassLoader classLoader) throws ClassNotFoundException {
        return Class.forName(mapName(className), initialize, classLoader);
    }

    // JDK 9+ callers also have a Module overload. The transformer forwards that descriptor too.
    public static Class<?> forName(Module module, String name) {
        return Class.forName(module, mapName(name));
    }

    private static String mapName(String name) {
        if (ArrayHandle.isArray(name)) {
            ArrayHandle array = new ArrayHandle(name);
            return array.arrayStart + mapName(array.originClassName) + array.arrayEnd;
        }
        if (!RemapRules.isNeedRemapClass(name) && !name.startsWith("net.minecraft.server.")) return name;
        return RemapUtils.fixPackageAndMapClass(name.replace('.', '/')).replace('/', '.');
    }

    // Class.getSimpleName
    public static String getSimpleName(Class<?> inst) {
        if (!RemapUtils.isNeedRemapClass(inst, false)) return inst.getSimpleName();
        String cache = simpleNameGetNameCache.get(inst);
        if (cache != null) return cache;
        String[] name = RemapUtils.reverseMapExternal(inst).split("\\.");
        String retn = RemapUtils.fixSimpleName(inst.getSimpleName(), name[name.length - 1]);
        simpleNameGetNameCache.put(inst, retn);
        return retn;
    }

    // Class.getDeclaredField
    public static Field getDeclaredField(Class<?> inst, String name) throws NoSuchFieldException, SecurityException {
        if (RemapUtils.isNeedRemapClass(inst, false))
            name = ReflectionTransformer.remapper.mapFieldName(RemapUtils.reverseMap(inst), name, null);
        return inst.getDeclaredField(name);
    }

    // Class.getDeclaredMethod
    public static Method getDeclaredMethod(Class<?> inst, String name, Class<?>...parameterTypes) throws NoSuchMethodException, SecurityException {
        if (RemapUtils.isNeedRemapClass(inst, true))
            name = RemapUtils.mapMethod(inst, name, parameterTypes);
        try {
            return inst.getDeclaredMethod(name, parameterTypes);
        } catch (NoClassDefFoundError e) {
            throw new NoSuchMethodException(e.toString());
        }
    }

    // Class.getDeclaredMethods
    public static Method[] getDeclaredMethods(Class<?> inst) {
        try {
            return inst.getDeclaredMethods();
        } catch (NoClassDefFoundError e) {
            return new Method[]{};
        }
    }

    // Class.getField
    public static Field getField(Class<?> inst, String name) throws NoSuchFieldException, SecurityException {
        if (RemapUtils.isNeedRemapClass(inst, true))
            name = RemapUtils.mapFieldName(inst, name);
        return inst.getField(name);
    }

    // Class.getMethod
    public static Method getMethod(Class<?> inst, String name, Class<?>...parameterTypes) throws NoSuchMethodException, SecurityException {
        if (RemapUtils.isNeedRemapClass(inst, true))
            name = RemapUtils.mapMethod(inst, name, parameterTypes);
        try {
            return inst.getMethod(name, parameterTypes);
        } catch (NoClassDefFoundError e) {
            throw new NoSuchMethodException(e.toString());
        }

    }

    // Field.getName
    public static String getName(Field field) {
        if (!RemapUtils.isNeedRemapClass(field.getDeclaringClass(), false)) return field.getName();
        String cache = fieldGetNameCache.get(field);
        if (cache != null) return cache;
        String retn = RemapUtils.reverseFiled(field);
        fieldGetNameCache.put(field, retn);
        return retn;
    }

    // Method.getName
    public static String getName(Method method) {
        // A method declared by a plugin subclass has no entry under its own name. Caching
        // that Method globally would also retain the plugin loader after disablePlugin().
        if (!RemapUtils.isNeedRemapClass(method.getDeclaringClass(), false)) return method.getName();
        String cache = methodGetNameCache.get(method);
        if (cache != null) return cache;
        String retn = RemapUtils.reverseMethodName(method);
        methodGetNameCache.put(method, retn);
        return retn;
    }

    // ClassLoader.loadClass
    public static Class<?> loadClass(ClassLoader inst, String className) throws ClassNotFoundException {
        if (RemapRules.isNeedRemapClass(className) || className.startsWith("net.minecraft."))
            className = RemapUtils.fixPackageAndMapClass(className.replace('.', '/')).replace('/', '.');
        return inst.loadClass(className);
    }
}
