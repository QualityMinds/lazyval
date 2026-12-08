package com.qualityminds.lazyval.testkit.internal.toolchain.kotlin;

import com.google.devtools.ksp.processing.KSPConfig;
import com.google.devtools.ksp.processing.KSPJvmConfig;
import com.google.devtools.ksp.processing.KSPLogger;
import com.google.devtools.ksp.processing.SymbolProcessorProvider;
import com.qualityminds.lazyval.testkit.dependencies.Dependency;
import com.qualityminds.lazyval.testkit.internal.Versions;
import com.qualityminds.lazyval.testkit.scenarios.Scenario;

import java.io.File;
import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/**
 * First step in the Kotlin toolchain: runs KSP2 against the scenario sources.
 * <p>
 * KSP itself is started by {@link KotlinToolchainLoaders#executeKsp}. This step prepares what KSP is given: its
 * configuration, a logger, and the symbol processors.
 * <p>
 * The processors are found in the processor loader, which is created for each run. It holds the core module and the
 * scenario's dependencies. Its parent is the class loader {@link #create} gets, which is the thread's context class
 * loader as {@code Testkit} passes it, so Lazyval's processor and the generator under test are found the way the
 * test framework sees them. That loader must leave KSP's API and {@code kotlin.*} to the loader that loaded the
 * Testkit, as the test class loader itself and any child of it do: the processors have to agree with KSP on these
 * classes (see "The KSP loader" in {@link KotlinToolchainLoaders}).
 * <p>
 * While KSP runs, the processor loader is also the thread's context class loader. Lazyval's processor finds its
 * generators with a {@code ServiceLoader} that reads it, and a generator may come with the scenario's dependencies.
 * The swap is tightly scoped because later steps (kotlinc, javac) must not see it.
 * <p>
 * Closing the step releases the processor loader's open file handles. Required for clean test repetition.
 */
class KspStep implements AutoCloseable {

    private final KSPConfig config;
    private final List<SymbolProcessorProvider> providers;
    private final KSPLogger logger;
    private final URLClassLoader processorClassloader;

    private KspStep(KSPConfig config, List<SymbolProcessorProvider> providers, KSPLogger logger,
                    URLClassLoader processorClassloader) {
        this.config = config;
        this.providers = providers;
        this.logger = logger;
        this.processorClassloader = processorClassloader;
    }

    StepOutcome run() {
        var original = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(processorClassloader);
            return KotlinToolchainLoaders.executeKsp(config, providers, logger)
                    ? StepOutcome.SUCCESS
                    : StepOutcome.COMPILE_ERROR;
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    @Override
    public void close() throws IOException {
        processorClassloader.close();
    }

    /**
     * Prepares KSP's run of the scenario: creates the processor loader, finds the symbol processors in it and builds
     * KSP's configuration.
     *
     * @param parentClassLoader parent of the processor loader; see the class documentation for what it has to
     *                          delegate
     */
    static KspStep create(
            ClassLoader parentClassLoader,
            ProjectLayout layout,
            Scenario.Descriptor scenarioDescriptor,
            List<File> library,
            LogCollector logCollector) {
        var processorClassloader = createProcessorClassloader(parentClassLoader, scenarioDescriptor);
        var providers = ServiceLoader.load(SymbolProcessorProvider.class, processorClassloader).stream()
                .map(ServiceLoader.Provider::get)
                .toList();
        return new KspStep(configure(layout, scenarioDescriptor, library), providers,
                new KspSlf4jLogger(logCollector), processorClassloader);
    }

    private static URLClassLoader createProcessorClassloader(
            ClassLoader parentClassLoader,
            Scenario.Descriptor scenarioDescriptor) {
        var classpath = new ArrayList<>(CoreModuleDependency.RESOLVED_FILE.toSet());
        scenarioDescriptor.dependencies().stream()
                .map(Dependency::resolve)
                .forEach(deps -> classpath.addAll(deps.toSet()));

        return new URLClassLoader(
                classpath.stream().map(f -> {
                    try {
                        return f.toURI().toURL();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }).toArray(java.net.URL[]::new),
                parentClassLoader
        );
    }

    private static KSPConfig configure(
            ProjectLayout layout,
            Scenario.Descriptor scenarioDescriptor,
            List<File> library) {
        try {
            var libraries = new ArrayList<>(CoreModuleDependency.RESOLVED_FILE.toSet());
            libraries.addAll(library);
            // Real Kotlin projects always have kotlin-stdlib on KSP's classpath; without it,
            // stdlib types (incl. @kotlin.jvm.Transient) resolve as <error>.
            KotlinToolchainDependencies.KOTLIN_STDLIB.resolve().forEach(libraries::add);
            scenarioDescriptor.dependencies().stream().map(Dependency::resolve).forEach(x -> libraries.addAll(x.toSet()));

            // the version of the compiler the Testkit pins, not whatever kotlin-stdlib the test classpath has
            var kotlinVersion = Versions.LAZYVAL_KOTLIN_VERSION;
            var builder = new KSPJvmConfig.Builder();
            builder.setJvmTarget(Versions.LAZYVAL_JVM_TARGET);
            builder.setLanguageVersion(kotlinVersion);
            builder.setApiVersion(majorMinor(kotlinVersion));
            builder.setModuleName(KotlinToolchain.MODULE_NAME);
            builder.setJdkHome(Path.of(System.getProperty("java.home")).toFile());
            builder.setProjectBaseDir(layout.projectDir().toFile());
            builder.setOutputBaseDir(Files.createDirectories(layout.buildDir()).toFile());
            builder.setClassOutputDir(Files.createDirectories(layout.classes()).toFile());
            builder.setJavaOutputDir(Files.createDirectories(layout.kspJavaOutput()).toFile());
            builder.setKotlinOutputDir(Files.createDirectories(layout.kspKotlinOutput()).toFile());
            builder.setResourceOutputDir(Files.createDirectories(layout.kspResourceOutput()).toFile());
            builder.setCachesDir(Files.createDirectories(layout.kspCachesDir()).toFile());
            builder.setSourceRoots(scenarioDescriptor.sources().stream().map(Path::toFile).toList());
            builder.setProcessorOptions(scenarioDescriptor.options().toMap());
            builder.setLibraries(List.copyOf(libraries));
            return builder.build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to setup KSP", e);
        }
    }

    /** {@code "2.5.0"} → {@code "2.5"}, the form KSP expects for the API version. */
    private static String majorMinor(String version) {
        var parts = version.split("\\.", 3);
        return parts.length < 2 ? version : parts[0] + "." + parts[1];
    }
}
