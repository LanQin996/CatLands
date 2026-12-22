package catserver.server.remapper;

/** Resolve the plugin caller without relying on removed SecurityManager internals. */
public final class ReflectionUtils {
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private ReflectionUtils() {}

    public static ClassLoader pluginCaller() {
        return WALKER.walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(type -> !type.getName().startsWith("catserver.server.remapper."))
                .findFirst().orElseThrow().getClassLoader());
    }
}
