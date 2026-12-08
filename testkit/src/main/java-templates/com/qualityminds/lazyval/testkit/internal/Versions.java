package com.qualityminds.lazyval.testkit.internal;

/**
 * Internal use only.
 * Versions filled in from the root pom when the Testkit is built: Lazyval's own, to resolve the version of
 * {@code InternalModuleDependencies} during testkit execution, and those of the Kotlin toolchain (see
 * {@code KotlinToolchainDependencies}).
 */
public interface Versions {

   /**
    * The version Lazyval was built with. Internal use only.
    */
   public static final String LAZYVAL_BUILD_VERSION = "${project.version}";

   /**
    * The version of KSP Lazyval is built with, and the one the Testkit runs. Internal use only.
    */
   public static final String LAZYVAL_KSP_VERSION = "${version.ksp}";

   /**
    * The version of Kotlin Lazyval is built with, and the one of the Testkit's Kotlin toolchain. Internal use only.
    */
   public static final String LAZYVAL_KOTLIN_VERSION = "${version.kotlin}";

   /**
    * The version of {@code kotlinx-coroutines} the Testkit's Kotlin compiler runs on. Internal use only.
    */
   public static final String LAZYVAL_KOTLINX_COROUTINES_VERSION = "${version.kotlinx-coroutines}";

   /**
    * The version of JetBrains' annotations the Testkit's Kotlin compiler runs on. Internal use only.
    */
   public static final String LAZYVAL_JETBRAINS_ANNOTATIONS_VERSION = "${version.jetbrains-annotations}";

   /**
    * Lazyval's Java baseline: the JVM target a scenario is compiled for unless it sets another one, and the lowest
    * it may set. Internal use only.
    */
   public static final int LAZYVAL_JVM_TARGET = ${version.java};
}
