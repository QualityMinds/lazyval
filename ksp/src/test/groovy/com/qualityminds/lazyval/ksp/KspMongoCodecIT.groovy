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

import java.nio.file.Files
import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.kotlinSource

@Title("KSP Generator Integration - MongoDB Codec")
class KspMongoCodecIT extends Specification {

    public static final Dependency dependencyJakartaAnnotations = new Dependency("jakarta.annotation", "jakarta.annotation-api", "3.0.0")
    public static final Dependency dependencyBson = new Dependency("org.mongodb", "bson", "5.6.5")
    public static final Dependency dependencyMongoDriverCore = new Dependency("org.mongodb", "mongodb-driver-core", "5.6.5")
    public static final Dependency dependencyQuarkusMongo = new Dependency("io.quarkus", "quarkus-mongodb-client", "3.34.5")
    public static final Dependency dependencyCdi = new Dependency("jakarta.enterprise", "jakarta.enterprise.cdi-api", "4.1.0")
    public static final Dependency dependencyInject = new Dependency("jakarta.inject", "jakarta.inject-api", "2.0.1")
    public static final Dependency dependencyQuarkusArc = new Dependency("io.quarkus.arc", "arc", "3.34.5")

    private static final String GENERATED_FILE_NAME = "LazyvalMongoCodecs.kt"

    @TempDir()
    Path projectDir
    @Shared
    def testkitKotlin = Testkit.kotlin()

    void "MongoDB Codec with combined Scenarios, including the Quarkus registrar"() {
        given: 'a compiler run with all sources and the Quarkus mongo client on the classpath'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(
                        dependencyBson,
                        dependencyJakartaAnnotations,
                        dependencyMongoDriverCore,
                        dependencyQuarkusMongo,
                        dependencyCdi,
                        dependencyInject,
                        dependencyQuarkusArc)

        and: 'approvals for the generated codecs provider and the auto-registered Quarkus registrar'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME",
                        "approvals/mongocodec/$GENERATED_FILE_NAME"),
                Approval.KotlinSource.at("test/boundary/persistence/mongodb/LazyvalMongoCodecRegistrar.kt",
                        "approvals/mongocodec/LazyvalMongoCodecRegistrar.kt")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)
    }


    void "Package override by generator works as expected"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyBson)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.mongodb.package", "test.custom")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Kotlin.Success(kotlinSource("test/custom/$GENERATED_FILE_NAME"))

        and: 'file is at correct package'
        testkitKotlin.generatedKotlinSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME").toFile().exists()
    }

    void "OrderDate wrapping LocalDate generates a valid codec"() {
        given:
        def scenario = Scenario.Kotlin.orderDate().withDependencies(dependencyBson)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))
    }

    void "MongoDB on Quarkus skips auto-registration with #option=false"() {
        given: 'the Quarkus mongo client on the classpath, so there is a registrar to leave out'
        def scenario = Scenario.Kotlin.combined()
                .withDependencies(
                        dependencyBson,
                        dependencyJakartaAnnotations,
                        dependencyMongoDriverCore,
                        dependencyQuarkusMongo,
                        dependencyCdi,
                        dependencyInject,
                        dependencyQuarkusArc)
                .withOption(option, "false")

        and: 'only the codecs, the same as with registration'
        List<Approval.ForKotlin> approvals = [
                Approval.KotlinSource.at("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME",
                        "approvals/mongocodec/$GENERATED_FILE_NAME")
        ]

        when:
        def result = testkitKotlin.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Kotlin.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.mongodb.register"]
    }

    void "the replaced option lazyval.mongodb.quarkus.register is reported instead of ignored"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.quarkus.register", "false")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Failure(
                "Lazyval: [mongodb] Option 'lazyval.mongodb.quarkus.register' was replaced by 'lazyval.mongodb.register'.")
    }

    void "a user codec takes precedence over the generated ones"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "valid-codec",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/ValidMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "scenarios.mongocodecs.ValidMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))

        and: 'generated file references the user codec'
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/LazyvalMongoCodecs.kt").toFile().text
        generated.contains("scenarios.mongocodecs.ValidMongoCodec()")

        and: 'get() looks at the user codecs before the generated ones'
        generated =~ /(?s)for \(userCodec in userCodecs\).*if \(clazz == Quantity::class\.java\)/
    }

    void "multiple valid user codecs are all included in declared order"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "multiple-valid-codecs",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/ValidMongoCodec.kt",
                "scenarios/mongocodecs/AnotherValidMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs",
                "scenarios.mongocodecs.ValidMongoCodec,scenarios.mongocodecs.AnotherValidMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/LazyvalMongoCodecs.kt").toFile().text
        def validIdx = generated.indexOf("scenarios.mongocodecs.ValidMongoCodec()")
        def anotherIdx = generated.indexOf("scenarios.mongocodecs.AnotherValidMongoCodec()")
        validIdx >= 0
        anotherIdx > validIdx
    }

    void "whitespace and empty segments in option are tolerated"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "whitespace-in-option",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/ValidMongoCodec.kt",
                "scenarios/mongocodecs/AnotherValidMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs",
                " scenarios.mongocodecs.ValidMongoCodec , , scenarios.mongocodecs.AnotherValidMongoCodec ")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/LazyvalMongoCodecs.kt").toFile().text
        generated.contains("scenarios.mongocodecs.ValidMongoCodec()")
        generated.contains("scenarios.mongocodecs.AnotherValidMongoCodec()")
    }

    void "missing class FQN fails the build"() {
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "com.example.Missing")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("lazyval.mongodb.codecs") && it.contains("com.example.Missing") && it.contains("not found on compile classpath")
        }
    }

    void "class that does not implement Codec fails the build"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "not-implementing-interface",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/NotAMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "scenarios.mongocodecs.NotAMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.mongocodecs.NotAMongoCodec") && it.contains("does not implement") && it.contains("Codec")
        }
    }

    void "internal codec from the current module succeeds"() {
        given: 'NonPublicMongoCodec is declared `internal` and lives in the same KSP-processed module'
        def scenario = Scenario.Kotlin.of(
                "internal-codec",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/NonPublicMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "scenarios.mongocodecs.NonPublicMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/LazyvalMongoCodecs.kt").toFile().text
        generated.contains("scenarios.mongocodecs.NonPublicMongoCodec()")
    }

    void "unconditionally inaccessible codec class fails the build"() {
        given: 'NonAccessibleMongoCodec is a top-level `private` (file-scoped) class'
        def scenario = Scenario.Kotlin.of(
                "file-private",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/NonAccessibleMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "scenarios.mongocodecs.NonAccessibleMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.mongocodecs.NonAccessibleMongoCodec") && it.contains("not accessible")
        }
    }

    void "codec without no-arg constructor fails the build"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "missing-no-arg-ctor",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/NoNoArgMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs", "scenarios.mongocodecs.NoNoArgMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure
        failure.errors().any {
            it.contains("scenarios.mongocodecs.NoNoArgMongoCodec") && it.contains("no-arg constructor")
        }
    }

    void "two invalid FQNs report both errors in one build"() {
        given:
        def scenario = Scenario.Kotlin.of(
                "invalid-fqns-reported",
                "scenarios/kotlin/Quantity.kt",
                "scenarios/mongocodecs/NotAMongoCodec.kt",
                "scenarios/mongocodecs/NoNoArgMongoCodec.kt")
                .withDependencies(dependencyBson)
        scenario.withOption("lazyval.mongodb.codecs",
                "scenarios.mongocodecs.NotAMongoCodec,scenarios.mongocodecs.NoNoArgMongoCodec")

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Failure
        def failure = result as Testresult.Kotlin.Failure

        and: 'NotAMongoCodec error is reported'
        failure.errors().any {
            it.contains("scenarios.mongocodecs.NotAMongoCodec") && it.contains("does not implement")
        }
        and: 'NoNoArgMongoCodec error is reported'
        failure.errors().any {
            it.contains("scenarios.mongocodecs.NoNoArgMongoCodec") && it.contains("no-arg constructor")
        }
    }

    void "Does not add '@Generated' when jakarta.annotations-api not on classpath"(){
        given:
        def scenario = Scenario.Kotlin.quantity().withDependencies(dependencyBson)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result == new Testresult.Kotlin.Success(kotlinSource("test/boundary/persistence/mongodb/$GENERATED_FILE_NAME"))

        and: 'doesnt contain @Generated'
        !Files.readString(testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/$GENERATED_FILE_NAME")).contains("@Generated")
    }

    void "an internal domain-primitive gets internal per-type functions"() {
        given: 'an internal domain-primitive, which a public function could not expose'
        def scenario = Scenario.Kotlin.ofSingle("scenarios/edge/InternalDomainPrimitive.kt")
                .withDependencies(dependencyBson)

        when:
        def result = testkitKotlin.run(projectDir, scenario)

        then:
        result instanceof Testresult.Kotlin.Success

        and:
        def generated = testkitKotlin.generatedKotlinSourcePath(projectDir, "test/boundary/persistence/mongodb/$GENERATED_FILE_NAME").toFile().text
        generated.contains("internal fun internalDomainPrimitiveCodec(")
    }
}
