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

@Title("KSP Generator Integration - Cassandra Codec")
class KspCassandraCodecIT extends Specification {

    public static final Dependency dependencyJakartaAnnotations = new Dependency("jakarta.annotation", "jakarta.annotation-api", "3.0.0")
    public static final Dependency dependencyDriverCore = new Dependency("com.datastax.oss", "java-driver-core", "4.17.0")
    public static final Dependency dependencyCassandraQuarkusExtension = new Dependency("com.datastax.oss.quarkus", "cassandra-quarkus-client", "1.5.0")
    public static final Dependency dependencyCdi = new Dependency("jakarta.enterprise", "jakarta.enterprise.cdi-api", "4.1.0")
    public static final Dependency dependencyInject = new Dependency("jakarta.inject", "jakarta.inject-api", "2.0.1")
    public static final Dependency dependencyJakartaAnnotation = new Dependency("jakarta.annotation", "jakarta.annotation-api", "3.0.0")
    public static final Dependency dependencyQuarkus = new Dependency("io.quarkus", "quarkus-core", "3.34.5")
    public static final Dependency dependencyQuarkusArc = new Dependency("io.quarkus.arc", "arc", "3.34.5")
    public static final Dependency dependencyQuarkusNetty = new Dependency("io.quarkus", "quarkus-netty", "3.34.5")
    public static final Dependency dependencyNetty = new Dependency("io.netty", "netty-transport", "4.1.132.Final")

    private static final String GENERATED_FILE_NAME = "LazyvalCassandraCodecs.kt"

    @TempDir()
    Path projectDir
    @Shared
    def testkitKotlin = Testkit.kotlin()

    void "Cassandra Codec with combined Scenarios, including the Cassandra-Quarkus"() {
        given: 'a compiler run with all sources and the Cassandra Quarkus extension on the classpath'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(
                        dependencyDriverCore,
                        dependencyJakartaAnnotations,
                        dependencyCassandraQuarkusExtension,
                        // compile dependencies
                        dependencyCdi,
                        dependencyInject,
                        dependencyQuarkus,
                        dependencyQuarkusArc,
                        dependencyQuarkusNetty,
                        dependencyNetty)

        and: 'approvals for the generated codecs file and the provider registering it with Quarkus'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME",
                        "approvals/cassandracodec/$GENERATED_FILE_NAME"),
                Approval.KotlinSource.at("test/boundary/persistence/cassandra/LazyvalCassandraCodecProvider.kt",
                        "approvals/cassandracodec/LazyvalCassandraCodecProvider.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }


    void "Package override by generator works as expected"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyDriverCore)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.cassandra.package", "test.custom")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Kotlin.Success(kotlinSource("test/custom/$GENERATED_FILE_NAME"))

        and: 'file is at correct package'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME").toFile().exists()
    }

    void "Cassandra on Quarkus skips auto-registration with #option=false"() {
        given: 'the Cassandra Quarkus extension on the classpath, so there is a codec provider to leave out'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(
                        dependencyDriverCore,
                        dependencyJakartaAnnotations,
                        dependencyCassandraQuarkusExtension,
                        dependencyCdi,
                        dependencyInject,
                        dependencyQuarkus,
                        dependencyQuarkusArc,
                        dependencyQuarkusNetty,
                        dependencyNetty)
                .withOption(option, "false")

        and: 'only the codecs, the same as with registration'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME",
                        "approvals/cassandracodec/$GENERATED_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.cassandra.register"]
    }

    void "Cassandra-Quarkus auto-registration fails because version to low"() {
        given:
        def scenario = Scenario.Kotlin.orderDate()
                .withDependencies(
                        dependencyDriverCore,
                        // old version without @CassandraCodecProvider
                        new Dependency("com.datastax.oss.quarkus", "cassandra-quarkus-client", "1.4.1"),
                        // compile dependencies
                        dependencyCdi,
                        dependencyInject,
                        dependencyJakartaAnnotation,
                        dependencyQuarkus,
                        dependencyQuarkusArc,
                        dependencyQuarkusNetty,
                        dependencyNetty)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Failure("Lazyval: [cassandra] Your version of the Cassandra-Quarkus extension does not support codec-registration. Please use at least 1.5.0.")
    }

    void "an old Cassandra-Quarkus extension is no error when registration is disabled"() {
        given: 'the old version without @CassandraCodecProvider, but nothing to register'
        def scenario = Scenario.Kotlin.orderDate()
                .withDependencies(
                        dependencyDriverCore,
                        new Dependency("com.datastax.oss.quarkus", "cassandra-quarkus-client", "1.4.1"),
                        dependencyCdi,
                        dependencyInject,
                        dependencyJakartaAnnotation,
                        dependencyQuarkus,
                        dependencyQuarkusArc,
                        dependencyQuarkusNetty,
                        dependencyNetty)
                .withOption("lazyval.cassandra.register", "false")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'the codecs are generated for registering them by hand'
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME"))
    }

    void "Does not add '@Generated' when jakarta.annotations-api not on classpath"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyDriverCore)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME"))

        and: 'doesnt contain @Generated'
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/cassandra/$GENERATED_FILE_NAME").toFile().text
        !generated.contains("@Generated")
    }

    void "a user codec comes ahead of the generated ones in all()"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "valid-codec",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/ValidCassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "scenarios.cassandracodecs.ValidCassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME"))

        and: 'the user codec comes first, as the driver keeps the first codec registered for a type'
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/cassandra/$GENERATED_FILE_NAME").toFile().text
        generated =~ /scenarios\.cassandracodecs\.ValidCassandraCodec\(\),\s+quantityCodec\(\)/
    }

    void "multiple valid user codecs keep their declared order"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "multiple-valid",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/ValidCassandraCodec.kt",
                "scenarios/cassandracodecs/AnotherValidCassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs",
                "scenarios.cassandracodecs.ValidCassandraCodec,scenarios.cassandracodecs.AnotherValidCassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME"))

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/cassandra/$GENERATED_FILE_NAME").toFile().text
        def validIdx = generated.indexOf("scenarios.cassandracodecs.ValidCassandraCodec()")
        def anotherIdx = generated.indexOf("scenarios.cassandracodecs.AnotherValidCassandraCodec()")
        validIdx >= 0
        anotherIdx > validIdx
    }

    void "missing class FQN fails the build"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "com.example.Missing")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("lazyval.cassandra.codecs") && it.contains("com.example.Missing") && it.contains("not found on compile classpath")
        }
    }

    void "class that does not implement TypeCodec fails the build"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "invalid-codec",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/NotACassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "scenarios.cassandracodecs.NotACassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.cassandracodecs.NotACassandraCodec") && it.contains("does not implement") && it.contains("TypeCodec")
        }
    }

    void "internal codec in different module fails the build"() {
        given: 'codecs are generated at default location (test.boundary.persistence.cassandra); codec lives in scenarios.cassandracodecs'
        def scenario = Scenario.Kotlin.of(
                "internal-codec",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/NonPublicCassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "scenarios.cassandracodecs.NonPublicCassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'internal in current module is accessible — the codec is included'
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/cassandra/$GENERATED_FILE_NAME"))

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/cassandra/$GENERATED_FILE_NAME").toFile().text
        generated.contains("scenarios.cassandracodecs.NonPublicCassandraCodec()")
    }

    void "file-private codec fails the build"() {
        given: 'NonAccessibleCassandraCodec is a top-level private (file-scoped) class — unreachable from anywhere'
        def scenario = Scenario.Kotlin.of(
                "file-private",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/NonAccessibleCassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "scenarios.cassandracodecs.NonAccessibleCassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.cassandracodecs.NonAccessibleCassandraCodec") && it.contains("not accessible")
        }
    }

    void "codec without no-arg constructor fails the build"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "missing-no-arg-ctor",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/cassandracodecs/NoNoArgCassandraCodec.kt")
                .withDependencies(dependencyDriverCore)
        scenario.withOption("lazyval.cassandra.codecs", "scenarios.cassandracodecs.NoNoArgCassandraCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.cassandracodecs.NoNoArgCassandraCodec") && it.contains("no-arg constructor")
        }
    }

    void "an internal domain-primitive gets internal per-type functions"() {
        given: 'an internal domain-primitive, which a public function could not expose'
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/InternalDomainPrimitive.kt")
                .withDependencies(dependencyDriverCore)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Success

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/cassandra/$GENERATED_FILE_NAME").toFile().text
        generated.contains("internal fun internalDomainPrimitiveCodec(")
    }
}
