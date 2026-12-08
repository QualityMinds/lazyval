package com.qualityminds.lazyval.testkit.internal.toolchain.kotlin;

import com.google.devtools.ksp.processing.KSPConfig;
import com.google.devtools.ksp.processing.KSPLogger;
import com.google.devtools.ksp.processing.SymbolProcessorProvider;
import com.qualityminds.lazyval.testkit.dependencies.Dependency;
import org.jetbrains.kotlin.buildtools.api.KotlinToolchains;

import java.io.File;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;

/**
 * Loads the Kotlin toolchain, the Kotlin compiler and KSP2, which the Testkit does not take from the test classpath
 * but resolves itself and runs in class loaders of its own.
 *
 * <h2>Why the toolchain is no dependency</h2>
 * On the test classpath the toolchain would be at the mercy of the project that uses the Testkit, because that
 * project's dependency management decides the versions. A BOM that manages Kotlin, such as Spring Boot's, pins
 * {@code kotlin-compiler-embeddable} and {@code kotlin-stdlib} to its own Kotlin version but leaves
 * {@code kotlin-build-tools-impl} alone, and the two mismatched halves fail inside the compiler with a
 * {@code NoClassDefFoundError}. Every project would also download the toolchain, well over 100 MB, including the ones
 * that only test Java generators. So the Testkit itself resolves the jars listed in
 * {@link KotlinToolchainDependencies}, at the versions given there, the same way as scenario dependencies (same
 * resolver, cache and configuration).
 *
 * <h2>Class loading in three rules</h2>
 * <ol>
 *     <li>A class loader gets its parent when it is created and keeps it for good. It asks that parent first and
 *     takes a class from its own jars only if the parent cannot find it. Lookups therefore go up the chain of
 *     parents, never down to a child.</li>
 *     <li>Every class that the bytecode of a class names is looked up through the loader that defined that class.
 *     The Testkit's classes are defined by the test class loader (precisely: the loader that loaded the Testkit), so
 *     they can only name classes this loader can see, never one that exists only in a child of it. The thread's
 *     context class loader plays no part in this. It only matters to code that asks for it, such as a
 *     {@link java.util.ServiceLoader} created without an explicit loader.</li>
 *     <li>A class is identified by its name <em>and</em> the loader that defined it. The same class file defined by
 *     two loaders gives two classes, and an object of one cannot be cast to the other.</li>
 * </ol>
 *
 * <h2>The loaders</h2>
 * Arrows point to a loader's parent:
 * <pre>
 *   compiler loader  → SharedApiClassesClassLoader → JDK    COMPILER jars                         once per JVM
 *   KSP loader       → test class loader                    KSP jars                              once per JVM
 *   processor loader → thread context class loader          core module, scenario dependencies    per run, see KspStep
 * </pre>
 *
 * <h3>The compiler loader</h3>
 * The compiler is isolated completely; the Kotlin Build Tools API was designed for this. Its API jar,
 * {@code kotlin-build-tools-api}, is an ordinary dependency of the Testkit; the implementation and the compiler are
 * not. {@link KotlinToolchains#loadImplementation} puts the resolved jars into a {@code URLClassLoader} whose parent
 * is a {@code SharedApiClassesClassLoader}. That one passes only the API package,
 * {@code org.jetbrains.kotlin.buildtools.api}, up to the test class loader, and looks up everything else,
 * {@code kotlin.*} included, in the JDK. The compiler therefore runs on its own
 * {@code kotlin-stdlib} and coroutines, whatever the test classpath holds. {@code loadImplementation} also takes the
 * one step down into that loader itself: it finds the implementation with a {@code ServiceLoader} and returns it
 * typed as the {@link KotlinToolchains} interface, a class both sides share. From there on, {@link KotlinCompileStep}
 * uses it with plain method calls.
 *
 * <h3>The KSP loader</h3>
 * KSP can only be isolated as far as the processors allow. Its entry point takes a {@link KSPConfig}, a list of
 * {@link SymbolProcessorProvider}s and a {@link KSPLogger}, and it hands objects of
 * {@code com.google.devtools.ksp.symbol.*} and {@code kotlin.*} to the processors. The processors, Lazyval's and the
 * generator under test, come from the test classpath, and so do these types ({@code symbol-processing-api},
 * {@code symbol-processing-common-deps}, {@code kotlin-stdlib}). By rule 3, KSP has to see exactly the same classes.
 * Hence the KSP loader's parent is the test class loader. Its own jar, {@code aa-embeddable} (see
 * {@link KotlinToolchainDependencies#KSP}), carries everything else KSP needs, relocated below {@code ksp.*}, so
 * nothing in it collides with the test classpath.
 * <p>
 * The test classpath may still hold an {@code aa-embeddable} of its own, for example from a KSP test harness the
 * project also uses. Asking the parent first, as rule 1 has it, would then run that copy at the project's version
 * against the Testkit's {@code KSPConfig}, which fails, e.g. with a {@code NoSuchMethodError}. So the KSP loader
 * ({@link KspClassLoader}) turns rule 1 around for what its own jar contains: those classes and resources come from
 * there, and only everything else from the parent. The shared types stay shared because {@code aa-embeddable}
 * contains none of the classes of {@code symbol-processing-api} or {@code symbol-processing-common-deps}. That holds
 * for KSP 2.3.15; check it again when upgrading KSP.
 *
 * <h3>Why KSP needs reflection</h3>
 * Unlike the Build Tools API, KSP has no API jar with an interface for its entry point.
 * {@code com.google.devtools.ksp.impl.KotlinSymbolProcessing} is a concrete class inside {@code aa-embeddable}, and
 * only the KSP loader has it. By rule 2, a {@code new KotlinSymbolProcessing(...)} in Testkit code would make the JVM
 * look the class up through the test class loader, which cannot see its child. Without {@code aa-embeddable} on the
 * test classpath that ends in a {@code NoClassDefFoundError}. With it, the test classpath's copy would be used
 * silently and the KSP loader bypassed.
 * <p>
 * So the Testkit steps down into the KSP loader explicitly, exactly once: {@code loadClass} on the KSP loader defines
 * {@code KotlinSymbolProcessing} there, and {@link #executeKsp} calls its constructor and {@code execute()}
 * reflectively. That is the only reflection in the Kotlin toolchain. Everything else stays plain Java: the arguments
 * and the logger are shared types and pass as they are, and the result, a {@code KotlinSymbolProcessing.ExitCode}
 * enum also defined by the KSP loader, is compared by name. Once the KSP loader has defined
 * {@code KotlinSymbolProcessing}, rule 2 does the rest. Every class it names is looked up through the KSP loader:
 * its internals come from {@code aa-embeddable}, the shared types from the test class loader.
 * <p>
 *
 * <h2>Lifetime</h2>
 * Each loader sits in a holder class that the JVM initializes on first access. So the toolchain is resolved, and
 * downloaded if need be, on the first Kotlin run and never for Java-only runs. It happens exactly once per JVM, even
 * with tests running in parallel, because the JVM initializes a class only once. If resolving fails, that first
 * access throws an {@link ExceptionInInitializerError} with the cause, and every later one a
 * {@link NoClassDefFoundError} ("Could not initialize class ..."). The first error is the one to look at.
 * <p>
 * The loaders are never closed. They live as long as the JVM, so the toolchain's classes are loaded once rather than
 * on every run. KSP also leaves a pooled thread behind (#175 T15), whose context class loader would keep the KSP
 * loader alive anyway.
 */
final class KotlinToolchainLoaders {

    /** The Kotlin compiler behind the Build Tools API's {@link KotlinToolchains}; see "The compiler loader". */
    static KotlinToolchains compiler() {
        return Compiler.TOOLCHAINS;
    }

    /**
     * Runs KSP: {@code new KotlinSymbolProcessing(config, providers, logger).execute()}, reflectively; see "Why KSP
     * needs reflection".
     *
     * @return {@code true} if KSP finished with {@code ExitCode.OK}, {@code false} if it reports
     *         {@code PROCESSING_ERROR}, which it does when a processor logged an error
     */
    static boolean executeKsp(KSPConfig config, List<SymbolProcessorProvider> providers, KSPLogger logger) {
        try {
            var ksp = Ksp.CONSTRUCTOR.newInstance(config, providers, logger);
            var exitCode = (Enum<?>) Ksp.EXECUTE.invoke(ksp);
            return "OK".equals(exitCode.name());
        } catch (InvocationTargetException e) {
            // KSP itself threw: rethrow that, as a direct call would, rather than reflection's wrapper
            if (e.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("KSP failed", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot call KSP's entry point", e);
        }
    }

    /** Holder of the compiler; see "Lifetime". */
    private static final class Compiler {
        static final KotlinToolchains TOOLCHAINS =
                KotlinToolchains.loadImplementation(paths(KotlinToolchainDependencies.COMPILER));
    }

    /** Holder of KSP's entry point; see "Lifetime". */
    private static final class Ksp {
        static final Constructor<?> CONSTRUCTOR;
        static final Method EXECUTE;

        static {
            // the KSP loader; its parent is the loader that loaded the Testkit, see "The KSP loader"
            var loader = new KspClassLoader(urls(KotlinToolchainDependencies.KSP),
                    KotlinToolchainLoaders.class.getClassLoader());
            try {
                // the explicit step down, see "Why KSP needs reflection"; the loader stays reachable through the class
                var type = loader.loadClass("com.google.devtools.ksp.impl.KotlinSymbolProcessing");
                CONSTRUCTOR = type.getConstructor(KSPConfig.class, List.class, KSPLogger.class);
                EXECUTE = type.getMethod("execute");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("KSP's entry point not found in " + KotlinToolchainDependencies.KSP, e);
            }
        }
    }

    private static List<Path> paths(List<Dependency> dependencies) {
        return dependencies.stream().flatMap(d -> d.resolve().stream()).map(File::toPath).toList();
    }

    private static URL[] urls(List<Dependency> dependencies) {
        return paths(dependencies).stream().map(p -> {
            try {
                return p.toUri().toURL();
            } catch (MalformedURLException e) {
                throw new UncheckedIOException(e);
            }
        }).toArray(URL[]::new);
    }

    private KotlinToolchainLoaders() {}
}
