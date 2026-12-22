package org.catlands.bridge;

import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** CatServer's legacy aliases plus deterministic disambiguation for colliding Forge keys. */
public final class RegistryNames {
    private static final Pattern OTHER = Pattern.compile("[^A-Z0-9_]");

    private RegistryNames() {}

    public static String alias(String key) {
        return OTHER.matcher(key.toUpperCase(Locale.ROOT).replace(':', '_')).replaceAll("");
    }

    public static String available(String name, Predicate<String> taken) {
        if (!taken.test(name)) return name;
        for (int i = 2; ; i++) {
            String candidate = name + '_' + i;
            if (!taken.test(candidate)) return candidate;
        }
    }
}
