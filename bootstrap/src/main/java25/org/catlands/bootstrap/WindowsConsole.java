package org.catlands.bootstrap;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** Enable ANSI for just the bootstrap on classic Windows consoles, without ever opening stdin. */
final class WindowsConsole implements AutoCloseable {
    private static final int ENABLE_VIRTUAL_TERMINAL_PROCESSING = 0x0004;
    private static final int STD_OUTPUT_HANDLE = -11;
    private static final int STD_ERROR_HANDLE = -12;
    private final List<MemorySegment> changed = new ArrayList<>(2);
    private final Arena arena = Arena.ofConfined();
    private MethodHandle getMode;
    private MethodHandle setMode;

    WindowsConsole() {
        try {
            var kernel = SymbolLookup.libraryLookup("kernel32.dll", arena);
            var linker = Linker.nativeLinker();
            var handle = linker.downcallHandle(kernel.findOrThrow("GetStdHandle"), FunctionDescriptor.of(ADDRESS, JAVA_INT));
            getMode = linker.downcallHandle(kernel.findOrThrow("GetConsoleMode"), FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
            setMode = linker.downcallHandle(kernel.findOrThrow("SetConsoleMode"), FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
            for (int stream : new int[]{STD_OUTPUT_HANDLE, STD_ERROR_HANDLE}) {
                MemorySegment output = (MemorySegment) handle.invokeExact(stream);
                if (change(output, true)) changed.add(output);
            }
        } catch (Throwable failure) {
            // Color is optional. An unsupported host or a redirected handle must not block startup.
            if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
            if (Boolean.getBoolean("catlands.debug")) failure.printStackTrace(System.err);
        }
    }

    private boolean change(MemorySegment output, boolean enable) throws Throwable {
        MemorySegment current = arena.allocate(JAVA_INT);
        if ((int) getMode.invokeExact(output, current) == 0) return false;
        int flags = current.get(JAVA_INT, 0);
        int mode = enable ? flags | ENABLE_VIRTUAL_TERMINAL_PROCESSING : flags & ~ENABLE_VIRTUAL_TERMINAL_PROCESSING;
        return mode != flags && (int) setMode.invokeExact(output, mode) != 0;
    }

    @Override public void close() {
        try {
            for (MemorySegment output : changed) change(output, false);
        } catch (Throwable failure) {
            if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
            if (Boolean.getBoolean("catlands.debug")) failure.printStackTrace(System.err);
        } finally {
            arena.close();
        }
    }
}
