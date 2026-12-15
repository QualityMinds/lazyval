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

import static com.qualityminds.lazyval.testkit.GeneratedFile.kotlinSource

@Title("KSP Generator Integration - JSON-B")
class KspJsonbIT extends Specification {

    public static final Dependency dependencyJakartaAnnotations = new Dependency("jakarta.annotation", "jakarta.annotation-api", "3.0.0")
    public static final Dependency dependencyJsonbApi = new Dependency("jakarta.json.bind", "jakarta.json.bind-api", "3.0.1")
    public static final Dependency dependencyJaxRsApi = new Dependency("jakarta.ws.rs", "jakarta.ws.rs-api", "3.1.0")
    public static final Dependency dependencyJakartaInject = new Dependency("jakarta.inject", "jakarta.inject-api", "2.0.1")
    public static final Dependency dependencyQuarkusJsonb = new Dependency("io.quarkus", "quarkus-jsonb", "3.34.5")

    private static final String GENERATED_FILE_NAME = "LazyvalJsonbAdapters.kt"
    private static final String GENERATED_RESOLVER_FILE_NAME = "LazyvalJsonbContextResolver.kt"
    private static final String GENERATED_CUSTOMIZER_FILE_NAME = "LazyvalJsonbConfigCustomizer.kt"

    @TempDir()
    Path projectDir

    @Shared
    def testkitKotlin = Testkit.kotlin()

    void "JSON-B with combined Scenarios"() {
        given: 'a compiler run with all sources'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(dependencyJsonbApi, dependencyJakartaAnnotations)

        and: 'a defined approval for the generated adapters file'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/jsonb/$GENERATED_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    void "JSON-B package override by generator works as expected"(){
        given:
        def scenario = Scenario.Kotlin.quantity()
                .withDependencies(dependencyJsonbApi)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.jsonb.package", "test.custom")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Kotlin.Success(kotlinSource("test/custom/$GENERATED_FILE_NAME"))

        and: 'file is at correct package'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME").toFile().exists()
    }

    void "JSON-B with JAX-RS generates ContextResolver for combined Scenarios"() {
        given:
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(dependencyJsonbApi, dependencyJaxRsApi, dependencyJakartaAnnotations)

        and: 'a defined approval for adapters and context resolver'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/jsonb/$GENERATED_FILE_NAME"),
                Approval.KotlinSource.at("test/$GENERATED_RESOLVER_FILE_NAME", "approvals/jsonb/$GENERATED_RESOLVER_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }

    void "JSON-B ContextResolver is generated at correct default location"(){
        given:
        def scenario = Scenario.Kotlin.quantity()
                .withDependencies(dependencyJsonbApi, dependencyJaxRsApi)

        when:
        testkitKotlin.run(projectDir, scenario)

        then: 'adapters file is generated'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/$GENERATED_FILE_NAME").toFile().exists()

        and: 'ContextResolver file is generated'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/$GENERATED_RESOLVER_FILE_NAME").toFile().exists()
    }

    void "JSON-B with JAX-RS skips auto-registration with #option=false"(){
        given: 'JAX-RS on the classpath, so there is a ContextResolver to leave out'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(dependencyJsonbApi, dependencyJaxRsApi, dependencyJakartaAnnotations)
                .withOption(option, "false")

        and: 'only the adapters, the same as with registration'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/$GENERATED_FILE_NAME", "approvals/jsonb/$GENERATED_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.jsonb.register"]
    }

    void "JSON-B emits a Singleton JsonbConfigCustomizer when Quarkus is on the classpath"(){
        given: 'Quarkus quarkus-jsonb (provides io.quarkus.jsonb.JsonbConfigCustomizer) is on the classpath'
        def scenario = Scenario.Kotlin.quantity()
                .withDependencies(dependencyJsonbApi, dependencyQuarkusJsonb, dependencyJakartaInject)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'the adapters and a separate customizer applying them are generated'
        result == new Testresult.Kotlin.Success(kotlinSource("test/$GENERATED_FILE_NAME"), kotlinSource("test/$GENERATED_CUSTOMIZER_FILE_NAME"))

        and: 'no ContextResolver is emitted (avoids registering the same adapters twice in Quarkus REST)'
        !testkitKotlin.generatedKotlinSourcePath(projectDir, "test/$GENERATED_RESOLVER_FILE_NAME").toFile().exists()
    }

    void "JSON-B ContextResolver is suppressed when both JAX-RS and Quarkus are on the classpath"(){
        given: 'JAX-RS and Quarkus quarkus-jsonb are both on the classpath'
        def scenario = Scenario.Kotlin.quantity()
                .withDependencies(dependencyJsonbApi, dependencyJaxRsApi,
                        dependencyQuarkusJsonb, dependencyJakartaInject)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'Quarkus wins: the adapters and the customizer are generated, no resolver'
        result == new Testresult.Kotlin.Success(kotlinSource("test/$GENERATED_FILE_NAME"), kotlinSource("test/$GENERATED_CUSTOMIZER_FILE_NAME"))

        and: 'ContextResolver file is not generated'
        !testkitKotlin.generatedKotlinSourcePath(projectDir, "test/$GENERATED_RESOLVER_FILE_NAME").toFile().exists()
    }

    void "Does not add '@Generated' when jakarta.annotations-api not on classpath"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyJsonbApi)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/$GENERATED_FILE_NAME"))

        and: 'doesnt contain @Generated'
        !result.content(kotlinSource("test/$GENERATED_FILE_NAME")).contains("@Generated")
    }

    void "an internal domain-primitive gets internal per-type members"() {
        given: 'an internal domain-primitive, which a public function could not expose'
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/InternalDomainPrimitive.kt")
                .withDependencies(dependencyJsonbApi)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Success

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/$GENERATED_FILE_NAME").toFile().text
        generated.contains("internal val INTERNAL_DOMAIN_PRIMITIVE_ADAPTER:")
    }
}
