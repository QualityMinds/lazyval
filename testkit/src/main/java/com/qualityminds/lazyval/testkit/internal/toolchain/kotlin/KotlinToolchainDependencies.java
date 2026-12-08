package com.qualityminds.lazyval.testkit.internal.toolchain.kotlin;

import com.qualityminds.lazyval.testkit.dependencies.Dependency;
import com.qualityminds.lazyval.testkit.internal.Versions;

import java.util.List;

/**
 * The jars of the Kotlin toolchain, which {@link KotlinToolchainLoaders} resolves and loads, all pinned to the versions
 * this Testkit was built and tested with ({@link Versions}, filled in from the root pom when the Testkit is built).
 * Centralized here so the {@code (groupId, artifactId)} pairs don't drift between {@link KspStep},
 * {@link KotlinCompileStep}, {@link JavaCompileStep} and {@link KotlinToolchainLoaders}.
 * <p>
 * The resolver fetches single jars and reads no poms, so each list has to name every jar its loader needs, not just
 * the top-level artifact. A missing jar shows up as a {@code NoClassDefFoundError} inside the toolchain. So after
 * upgrading Kotlin, check {@link #COMPILER} against what {@code kotlin-build-tools-impl} and
 * {@code kotlin-compiler-embeddable} declare, which changes between releases. {@link #KSP} is the exception: it is only
 * {@code aa-embeddable}, because the KSP loader takes the other jars KSP declares from the test classpath.
 */
final class KotlinToolchainDependencies {

    /** Both on the compiler's own classpath ({@link #COMPILER}) and on every scenario's compile classpath. */
    static final Dependency KOTLIN_STDLIB =
            new Dependency("org.jetbrains.kotlin", "kotlin-stdlib", Versions.LAZYVAL_KOTLIN_VERSION);

    static final List<Dependency> COMPILER = List.of(
            KOTLIN_STDLIB,
            new Dependency("org.jetbrains.kotlin", "kotlin-reflect", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-build-tools-impl", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-build-tools-cri-impl", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-tooling-core", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-compiler-embeddable", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-compiler-runner", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-daemon-client", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlin", "kotlin-daemon-embeddable", Versions.LAZYVAL_KOTLIN_VERSION),
            new Dependency("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", Versions.LAZYVAL_KOTLINX_COROUTINES_VERSION),
            new Dependency("org.jetbrains", "annotations", Versions.LAZYVAL_JETBRAINS_ANNOTATIONS_VERSION)
    );

    static final List<Dependency> KSP = List.of(
            new Dependency("com.google.devtools.ksp", "symbol-processing-aa-embeddable", Versions.LAZYVAL_KSP_VERSION)
    );

    private KotlinToolchainDependencies() {}
}
