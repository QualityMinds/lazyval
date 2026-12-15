package com.qualityminds.lazyval.ksp

import com.qualityminds.lazyval.ksp.internal.codegen.springdata.SpringDataGenerator
import com.qualityminds.lazyval.testkit.Approval
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.*

import java.nio.file.Path

import static com.qualityminds.lazyval.ksp.KspSpringDataStores.*
import static com.qualityminds.lazyval.testkit.GeneratedFile.kotlinSource

/**
 * Behaviour of the Spring Data generator under KSP: when it produces a configuration at all, where
 * that configuration lands, what it looks like per store, how it supersedes the native codec
 * generators, and whether the `@Generated` stamp is optional.
 *
 * The rules for user-supplied converters live in {@code KspSpringDataConverterRulesIT}; the stores
 * themselves are declared once in {@link KspSpringDataStores}.
 */
@Title("KSP Generator Integration - Spring Data")
class KspSpringDataIT extends Specification {

    private static final String GENERATED_FILE = "LazyvalSpringDataConfiguration.kt"
    private static final String CONVERTERS_FILE = "LazyvalSpringDataConverters.kt"
    private static final String GENERATED_AT_DEFAULT = "test/boundary/persistence/$GENERATED_FILE"
    private static final String CONVERTERS_AT_DEFAULT = "test/boundary/persistence/$CONVERTERS_FILE"
    /** The converters, and the configuration registering them. */
    private static final Testresult.Kotlin.Success BOTH_AT_DEFAULT = new Testresult.Kotlin.Success(
            kotlinSource(GENERATED_AT_DEFAULT), kotlinSource(CONVERTERS_AT_DEFAULT))

    @TempDir
    Path projectDir

    @Shared
    def testkitKotlin = Testkit.kotlin()

    // ── per store ────────────────────────────────────────────────────────────────────────────────

    @Unroll("#store with combined Scenarios")
    void "Combined scenarios compiles for all Spring-Data generators"() {
        given: 'a compiler run with all sources and the store specific classpath'
        def scenario = Scenario.Kotlin.combined().withDependencies(classpathFor(store))

        and: 'store-specific approvals'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at(CONVERTERS_AT_DEFAULT, "approvals/springdata/$store.approvalDir/$CONVERTERS_FILE"),
                Approval.KotlinSource.at(GENERATED_AT_DEFAULT, "approvals/springdata/$store.approvalDir/$GENERATED_FILE")
        ]

        when: 'the compiler runs'
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)

        where: 'all output matches the given approvals'
        store << ALL
    }

    @Unroll("disabling supersede lets the #store codec generator run alongside")
    void "disabled supersede generating additional files"() {
        given: 'the same scenario, but with supersede switched off'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(classpathFor(store))
                .withOption("lazyval.generators.supersede", "false")

        and: 'the approval still describes Spring-Data-only output'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at(CONVERTERS_AT_DEFAULT, "approvals/springdata/$store.approvalDir/$CONVERTERS_FILE"),
                Approval.KotlinSource.at(GENERATED_AT_DEFAULT, "approvals/springdata/$store.approvalDir/$GENERATED_FILE")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then: 'so the codec file shows up as unexpected — proving it is normally superseded'
        result == Testresult.Kotlin.ApprovalMismatch.of([
                new Testresult.Kotlin.ApprovalMismatch.Failure.UnexpectedFile("${store.supersededCodec}.kt")
        ])

        where:
        store << WITH_SUPERSEDED_CODEC
    }

    void "Spring Data Redis skips auto-registration with #option=false"() {
        given: 'the Redis store, whose configuration also contributes a BeanPostProcessor'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(classpathFor(REDIS))
                .withOption(option, "false")

        and: 'only the converters, the same as with registration'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at(CONVERTERS_AT_DEFAULT, "approvals/springdata/$REDIS.approvalDir/$CONVERTERS_FILE")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.springdata.register"]
    }

    // ── store independent ────────────────────────────────────────────────────────────────────────

    void "nothing is generated when no store module is on the classpath"() {
        given: 'spring-data-commons alone — no CustomConversions type to register with'
        def scenario = Scenario.Kotlin.quantity().withDependencies(baselineOnly())

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.NothingGenerated()
    }

    void "the configuration lands in the default package when no override is given"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(classpathFor(CASSANDRA))

        when:
        testkitKotlin.run(projectDir, scenario)

        then: 'base package from the generator default'
        testkitKotlin.generatedKotlinSourcePath(projectDir, GENERATED_AT_DEFAULT).toFile().exists()
    }

    void "lazyval.springdata.package overrides the target package"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(classpathFor(CASSANDRA))
        scenario.withOption("lazyval.springdata.package", "test.custom")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/custom/$GENERATED_FILE"), kotlinSource("test/custom/$CONVERTERS_FILE"))

        and:
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/custom/$GENERATED_FILE").toFile().exists()
    }

    @Unroll("Spring-Data's @Transient on the '#placement' compiles")
    void "Processor excludes derived state from validation when @Transient is present"() {
        given: 'a value type whose second, derived property carries the annotation'
        def scenario = Scenario.Kotlin.ofSingle(source).withDependencies(classpathFor(CASSANDRA))

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'the type is accepted and the converters are generated for the remaining property'
        result == BOTH_AT_DEFAULT

        where:
        placement               | source
        "field"                 | "scenarios/springdata/SpringDataTransientProperty.kt"
        "getter"                | "scenarios/springdata/SpringDataTransientGetter.kt"
        "constructor property"  | "scenarios/springdata/SpringDataTransientConstructorProperty.kt"
    }

    void "every store in the test registry has its option declared by the generator"() {
        given: 'the option keys this spec and the rules spec exercise'
        def expected = ALL*.optionKey

        expect: 'the generator advertises all of them, so none can be silently ignored'
        new SpringDataGenerator().supportedOptions().containsAll(expected)

        and: 'sanity — the registry is not empty, which would make the check vacuous'
        !expected.isEmpty()
    }

    /**
     * The `@Generated` stamp is optional for every generator: jakarta.annotation-api is not something
     * a consumer must depend on, so the annotation is emitted only when it is resolvable. Asserted
     * here because the Spring Data generator is the one with the widest classpath matrix, but the
     * behaviour comes from the shared {@code GeneratedStamp}.
     */
    void "the @Generated stamp is omitted when jakarta.annotation-api is absent"() {
        given:
        def scenario = Scenario.Kotlin.quantity()
                .withDependencies(classpathWithoutAnnotationApi(CASSANDRA))

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == BOTH_AT_DEFAULT

        and:
        !result.content(kotlinSource(GENERATED_AT_DEFAULT)).contains("@Generated")
        !result.content(kotlinSource(CONVERTERS_AT_DEFAULT)).contains("@Generated")
    }

    void "a payload converter and a Redis converter that would share a name are reported"() {
        given: 'IsbnRedis with ReadConverter and Isbn with RedisReadConverter, with a payload store next to Redis'
        def scenario = Scenario.Kotlin.of("converter-name clash", "scenarios/kotlin/Isbn.kt", "scenarios/edge/IsbnRedis.kt")
                .withDependencies(((classpathFor(MONGO) as List) + (classpathFor(REDIS) as List)).unique())

        expect:
        testkitKotlin.run(projectDir, scenario) == new Testresult.Kotlin.Failure("Lazyval: [spring-data] types " +
                "[scenarios.edge.IsbnRedis, scenarios.kotlin.Isbn] would share the name 'ISBN_REDIS_READ_CONVERTER' " +
                "in the generated code; rename one of them")
    }

    void "an internal domain-primitive gets internal per-type members"() {
        given: 'an internal domain-primitive, with a payload store next to Redis'
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/InternalDomainPrimitive.kt")
                .withDependencies(((classpathFor(MONGO) as List) + (classpathFor(REDIS) as List)).unique())

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Success

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, CONVERTERS_AT_DEFAULT).toFile().text
        generated.contains("internal val INTERNAL_DOMAIN_PRIMITIVE_READ_CONVERTER:")
        generated.contains("internal val INTERNAL_DOMAIN_PRIMITIVE_REDIS_READ_CONVERTER:")
        generated.contains("internal val INTERNAL_DOMAIN_PRIMITIVE_SERIALIZER:")
        generated.contains("internal val INTERNAL_DOMAIN_PRIMITIVE_KEY_CONVERTER:")
    }
}
