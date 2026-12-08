package com.qualityminds.lazyval.testkit.internal.toolchain

import com.qualityminds.lazyval.testkit.internal.Versions
import com.qualityminds.lazyval.testkit.internal.toolchain.java.JavaToolchain
import com.qualityminds.lazyval.testkit.internal.toolchain.kotlin.KotlinToolchain
import com.qualityminds.lazyval.testkit.internal.toolchain.kotlin.Step
import com.qualityminds.lazyval.testkit.internal.toolchain.kotlin.StepOutcome
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import com.qualityminds.lazyval.testkit.scenarios.ScenarioFactory
import spock.lang.Requires
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.internal.toolchain.ClassFiles.majorVersion
import static com.qualityminds.lazyval.testkit.internal.toolchain.ClassFiles.majorVersionOf

/**
 * Pins that a scenario's JVM target reaches the compilers: javac's {@code --release}, and kotlinc's
 * {@code -jvm-target} and {@code -Xjdk-release}. Each compiler is checked on both halves of the target, the bytecode
 * version it writes and the JDK API it compiles against, since without {@code --release} or {@code -Xjdk-release}
 * the API is that of the newer JDK running the tests.
 *
 * Drives the toolchains directly, with no processor, for the reason given in {@code LibraryClasspathIT}. KSP's JVM
 * target and the javac step for KSP-generated Java come from the same descriptor value, but need a processor to be
 * observed.
 */
class ToolchainJvmTargetSpec extends Specification {

    private static final int BASELINE = Versions.LAZYVAL_JVM_TARGET

    @TempDir
    Path projectDir

    void "Javac compiles for Lazyval's baseline by default"() {
        when:
        def result = runJava(Scenario.Java.isbn())

        then:
        result.isSuccessful()
        majorVersion(JavaToolchain.classOutputDir(projectDir).resolve('scenarios/java/Isbn.class')) == majorVersionOf(BASELINE)
    }

    void "Javac rejects JDK API newer than the baseline, although the JDK running the tests has it"() {
        when:
        def result = runJava(Scenario.Java.ofSingle('jvmtarget/Stops.java'))

        then:
        !result.isSuccessful()
        result.errors.any { it.contains('SequencedCollection') }
    }

    void "Javac rejects syntax newer than the baseline"() {
        when: 'an unnamed variable, which compiled with Success while javac took the level of the JDK running it'
        def result = runJava(Scenario.Java.ofSingle('jvmtarget/UnnamedVariable.java'))

        then:
        !result.isSuccessful()
    }

    @Requires({ jvm.isJavaVersionCompatible(21) })
    void "Javac compiles for the target a scenario sets, API included"() {
        when:
        def result = runJava(Scenario.Java.ofSingle('jvmtarget/Stops.java').withJvmTarget(21))

        then:
        result.isSuccessful()
        majorVersion(JavaToolchain.classOutputDir(projectDir).resolve('jvmtarget/Stops.class')) == majorVersionOf(21)
    }

    void "Kotlinc compiles a JVM record for Lazyval's baseline by default"() {
        when: 'a JVM record, which kotlinc accepts only with -jvm-target 16 or later'
        def result = runKotlin(Scenario.Kotlin.ofSingle('jvmtarget/RecordEmail.kt'))

        then:
        result.stepOutcomes()[Step.KOTLINC] == StepOutcome.SUCCESS
        majorVersion(projectDir.resolve('build/classes/jvmtarget/RecordEmail.class')) == majorVersionOf(BASELINE)
    }

    void "Kotlinc rejects JDK API newer than the baseline, although the JDK running the tests has it"() {
        when: 'without -Xjdk-release, -jvm-target alone would compile this to Java 17 bytecode'
        def result = runKotlin(Scenario.Kotlin.ofSingle('jvmtarget/Stops.kt'))

        then:
        result.stepOutcomes()[Step.KOTLINC] == StepOutcome.COMPILE_ERROR
        result.errors().any { it.contains('SequencedCollection') }
    }

    @Requires({ jvm.isJavaVersionCompatible(21) })
    void "Kotlinc compiles for the target a scenario sets, API included"() {
        when:
        def result = runKotlin(Scenario.Kotlin.ofSingle('jvmtarget/Stops.kt').withJvmTarget(21))

        then:
        result.stepOutcomes()[Step.KOTLINC] == StepOutcome.SUCCESS
        majorVersion(projectDir.resolve('build/classes/jvmtarget/Stops.class')) == majorVersionOf(21)
    }

    private JavaToolchain.Result runJava(ScenarioFactory<Scenario.Java> factory) {
        JavaToolchain.create(projectDir, factory.build().desc()).withCloseable { it.run() }
    }

    private KotlinToolchain.Result runKotlin(ScenarioFactory<Scenario.Kotlin> factory) {
        KotlinToolchain.create(getClass().classLoader, projectDir, factory.build().desc()).withCloseable { it.run() }
    }
}
