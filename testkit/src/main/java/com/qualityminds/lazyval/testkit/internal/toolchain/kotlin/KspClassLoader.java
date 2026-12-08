package com.qualityminds.lazyval.testkit.internal.toolchain.kotlin;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Enumeration;

/**
 * The KSP loader: takes every class and resource its own jars contain from there, and everything else from its
 * parent. See "The KSP loader" in {@link KotlinToolchainLoaders} for why.
 */
final class KspClassLoader extends URLClassLoader {

    KspClassLoader(URL[] urls, ClassLoader parent) {
        super("lazyval-testkit-ksp", urls, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            var type = findLoadedClass(name);
            if (type == null && !name.startsWith("java.")) {
                try {
                    type = findClass(name);
                } catch (ClassNotFoundException notInOwnJars) {
                    // not KSP's own: the shared API, kotlin.* and the like come from the parent
                }
            }
            if (type == null) {
                type = super.loadClass(name, false);
            }
            if (resolve) {
                resolveClass(type);
            }
            return type;
        }
    }

    @Override
    public URL getResource(String name) {
        var own = findResource(name);
        return own != null ? own : super.getResource(name);
    }

    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
        var own = findResources(name);
        return own.hasMoreElements() ? own : super.getResources(name);
    }
}
