package com.qualityminds.lazyval.ksp

import com.qualityminds.lazyval.testkit.Approval
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.*

@Title("KSP Generator Integration - Mapstruct")
class KspMapstructIT extends Specification {

    public static final Dependency dependencyJakartaAnnotations = new Dependency("jakarta.annotation", "jakarta.annotation-api", "3.0.0")
    public static final Dependency dependencyMapstruct = new Dependency("org.mapstruct", "mapstruct", "1.6.3")
    public static final String GENERATED_FILE_NAME = "LazyvalMapper.kt"

    @TempDir()
    Path projectDir

    @Shared
    def testkitKotlin = Testkit.kotlin()

    void "Mapstruct with combined Scenarios"() {
        given: 'a compiler run with all sources'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'a defined approval for the generated mapper'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/mapstruct/$GENERATED_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    /**
     * The mapper is Kotlin, so it uses the declared names, whatever the JVM calls the member: `@JvmName` on
     * a getter or on a factory, a companion factory without `@JvmStatic`, a named companion, and `internal`
     * factories. The mapper stays public for the latter, since only the factory is internal, not the type.
     */
    void "Mapstruct uses the Kotlin names where the JVM names differ"() {
        given: 'one domain-primitive per way a JVM name can be moved'
        def scenario = Scenario.Kotlin.of("mapstruct-jvm-names",
                "scenarios/edge/PropertyWithRenamedJvmName.kt",
                "scenarios/edge/FactoryWithRenamedJvmName.kt",
                "scenarios/edge/FactoryWithoutJvmStatic.kt",
                "scenarios/edge/FactoryOnNamedCompanion.kt",
                "scenarios/edge/InternalFactoryWithJvmName.kt",
                "scenarios/edge/InternalFactoryOnCompanion.kt")
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'a defined approval for the generated mapper'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/mapstruct/LazyvalMapperJvmNames.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    /**
     * A `value class` payload: the mapper trades in the erased `Int`, as a value class in the signature would
     * mangle the function's JVM name, and re-wraps through `Score.of` rather than through `Score`'s public
     * constructor.
     *
     * Compilation cannot distinguish the two construction routes — both are valid Kotlin — yet only one
     * honours the factory's `require`. The shim generated for Java is approved for the same reason.
     */
    void "Mapstruct unwraps a value-class payload"() {
        given:
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/ValueClassFactoryPreferred.kt")
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'approvals for the mapper and for the shim generated next to it'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME",
                        "approvals/mapstruct/LazyvalMapperValueClass.kt"),
                Approval.KotlinSource.at("scenarios/edge/ValueClassFactoryPreferredJvmAccess.kt",
                        "approvals/mapstruct/ValueClassFactoryPreferredJvmAccess.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    /**
     * Kotlin keywords are valid names in backticks, which KSP reports without them. The mapper has to put them
     * back for a property, a factory, and everything a value class is reached through, including its package.
     */
    void "Mapstruct escapes names that are Kotlin keywords"() {
        given: 'domain-primitives naming their members and their package after keywords'
        def scenario = Scenario.Kotlin.of("mapstruct-keywords",
                "scenarios/edge/KeywordProperty.kt",
                "scenarios/edge/KeywordFactory.kt",
                "scenarios/edge/KeywordValueClassPayload.kt")
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'approvals for the mapper and for the shim of the value class'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/mapstruct/LazyvalMapperKeywords.kt"),
                Approval.KotlinSource.at("scenarios/edge/in/KeywordValueClassPayloadJvmAccess.kt",
                        "approvals/mapstruct/KeywordValueClassPayloadJvmAccess.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    void "Mapstruct maps a boxed payload of a shared Java type as the reference it is"() {
        given: 'a type from a shared Java module whose payload is an Integer, which Kotlin sees as Int'
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/SharedPointsConfig.kt")
                .withJavaLibrary("scenarios/shared/Points.java")
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'the payload mapped as Int?, which is an Integer in the signature MapStruct sees'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/mapstruct/LazyvalMapperSharedJavaPayload.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    /**
     * A public declaration can't expose an internal type, and `@JvmStatic` is not allowed on an internal member
     * of an interface's companion. So a single internal domain-primitive makes the whole mapper internal.
     */
    void "An internal domain-primitive makes the mapper internal"() {
        given: 'a public and an internal domain-primitive'
        def scenario = Scenario.Kotlin.of("mapstruct-internal",
                "scenarios/kotlin/Isbn.kt",
                "scenarios/edge/InternalDomainPrimitive.kt")
                .withDependencies(dependencyMapstruct, dependencyJakartaAnnotations)

        and: 'a defined approval for the generated mapper'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/mapstruct/LazyvalMapperInternal.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    void "Warning is issued when package is not configured in any way"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyMapstruct)
        and: 'no base-package nor generator-package is configured '
        scenario.withDisabledBasePackage()

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'warning is issued'
        def expectedWarning = "Lazyval: Neither configuration for 'lazyval.generators.basePackage' nor 'lazyval.mapstruct.package' is set. Falling back to package of first element: 'scenarios.kotlin'"
        result == new Testresult.Kotlin.Success(kotlinSource("scenarios/kotlin/$GENERATED_FILE_NAME")).withWarnings(expectedWarning)
    }

    void "Package override by Generator works as expected"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyMapstruct)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.mapstruct.package", "test.custom")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Kotlin.Success(kotlinSource("test/custom/$GENERATED_FILE_NAME"))

        and: 'file is at correct package'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME").toFile().exists()
    }

    void "Does not add '@Generated' when jakarta.annotations-api not on classpath"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyMapstruct)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/$GENERATED_FILE_NAME"))

        and: 'doesnt contain @Generated'
        !result.content(kotlinSource("test/$GENERATED_FILE_NAME")).contains("@Generated")
    }
}