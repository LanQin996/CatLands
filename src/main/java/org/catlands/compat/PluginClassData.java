package org.catlands.compat;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.CodeSigner;
import java.security.CodeSource;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/** A class and the metadata belonging to its actual jar or directory, not necessarily the main plugin jar. */
public record PluginClassData(byte[] bytes, CodeSource source, Manifest manifest) {
    public static PluginClassData read(JarFile file, JarEntry entry, URL location, Manifest manifest) throws IOException {
        try (var stream = file.getInputStream(entry)) {
            return new PluginClassData(stream.readAllBytes(), new CodeSource(location, entry.getCodeSigners()), manifest);
        }
    }

    public static PluginClassData read(URL resource, String classPath) throws IOException {
        var connection = resource.openConnection();
        connection.setUseCaches(false);
        try (var stream = connection.getInputStream()) {
            byte[] bytes = stream.readAllBytes();
            if (connection instanceof JarURLConnection archive) {
                var source = new CodeSource(archive.getJarFileURL(), archive.getJarEntry().getCodeSigners());
                return new PluginClassData(bytes, source, archive.getManifest());
            }
            int depth = (int) classPath.chars().filter(ch -> ch == '/').count();
            URL root = resource.toURI().resolve("./" + "../".repeat(depth)).toURL();
            return new PluginClassData(bytes, new CodeSource(root, (CodeSigner[]) null), null);
        } catch (URISyntaxException e) {
            throw new IOException("Invalid plugin class URL " + resource, e);
        }
    }

    @FunctionalInterface
    public interface PackageDefiner {
        Package define(String name, Manifest manifest, URL location);
    }

    public void ensurePackage(ClassLoader loader, String className, PackageDefiner definer) {
        int dot = className.lastIndexOf('.');
        if (dot < 0) return;
        String name = className.substring(0, dot);
        Package pkg = loader.getDefinedPackage(name);
        if (pkg == null) {
            try {
                definer.define(name, manifest == null ? new Manifest() : manifest, source.getLocation());
                return;
            } catch (IllegalArgumentException duplicate) {
                pkg = loader.getDefinedPackage(name);
                if (pkg == null) throw duplicate;
            }
        }
        checkPackage(pkg);
    }

    /** Manual defineClass must enforce the same sealing boundary as URLClassLoader. */
    private void checkPackage(Package pkg) {
        if (pkg.isSealed()) {
            if (!pkg.isSealed(source.getLocation())) throw new SecurityException("Sealed package " + pkg.getName());
        } else if (manifest != null) {
            var attr = manifest.getAttributes(pkg.getName().replace('.', '/') + '/');
            String sealed = attr == null ? null : attr.getValue(Attributes.Name.SEALED);
            if (sealed == null) sealed = manifest.getMainAttributes().getValue(Attributes.Name.SEALED);
            if (Boolean.parseBoolean(sealed)) throw new SecurityException("Cannot seal existing package " + pkg.getName());
        }
    }
}
