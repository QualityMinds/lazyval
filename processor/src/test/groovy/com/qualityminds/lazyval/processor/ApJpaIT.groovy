package com.qualityminds.lazyval.processor

import com.qualityminds.lazyval.testkit.Approval
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.*

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.javaSource

@Title("Generator Integration - JPA")
class ApJpaIT extends Specification {

    public static final Dependency dependencyJakartaPersistence = new Dependency("jakarta.persistence", "jakarta.persistence-api", "3.2.0")

    @TempDir()
    Path projectDir

    @Shared
    def testkitJava = Testkit.java()


    void "JPA with combined Scenarios"(){
        given: 'a compiler run with all sources'
        def scenario = Scenario.Java.combined().withDependencies(dependencyJakartaPersistence)

        and: 'a defined approval for each generated file'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/boundary/persistence/jpa/QuantityAttributeConverter.java", "approvals/jpa/QuantityAttributeConverter.java"),
                Approval.JavaSource.at("test/boundary/persistence/jpa/IsbnAttributeConverter.java", "approvals/jpa/IsbnAttributeConverter.java"),
                Approval.JavaSource.at("test/boundary/persistence/jpa/OrderDateAttributeConverter.java", "approvals/jpa/OrderDateAttributeConverter.java"),
                Approval.JavaSource.at("test/boundary/persistence/jpa/IdsProductIdAttributeConverter.java", "approvals/jpa/IdsProductIdAttributeConverter.java")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)
    }

    void "JPA skips auto-registration with #option=false"(){
        given:
        def scenario = Scenario.Java.quantity()
                .withDependencies(dependencyJakartaPersistence)
                .withOption(option, "false")

        and: 'the converter without autoApply, so it only applies where an attribute names it'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/boundary/persistence/jpa/QuantityAttributeConverter.java",
                        "approvals/jpa/QuantityAttributeConverterWithoutAutoApply.java")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.jpa.register"]
    }

    void "Package override by generator works as expected"(){
        given:
        def scenario = Scenario.Java.quantity().withDependencies(dependencyJakartaPersistence)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.jpa.package", "test.custom")

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'file is generated in the overridden package'
        result == new Testresult.Java.Success(javaSource("test/custom/QuantityAttributeConverter.java"))

        and: 'file is at correct package'
        testkitJava.generatedSourcePath(projectDir, "test/custom/QuantityAttributeConverter.java").toFile().exists()
    }

    @Unroll("JPA's @Transient on the '#placement' compiles")
    void "Processor excludes derived state from validation when @Transient is present"() {
        given: 'a value type whose second, derived value carries the annotation'
        def scenario = Scenario.Java.ofSingle(source).withDependencies(dependencyJakartaPersistence)

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'the type is accepted and a converter is generated for the remaining value'
        result == new Testresult.Java.Success(javaSource("test/boundary/persistence/jpa/$converter"))

        where:
        placement           | source                                            | converter
        "field"             | "scenarios/jpa/JpaTransientField.java"            | "JpaTransientFieldAttributeConverter.java"
        "getter"            | "scenarios/jpa/JpaTransientGetter.java"           | "JpaTransientGetterAttributeConverter.java"
        "record component"  | "scenarios/jpa/JpaTransientRecordComponent.java"  | "JpaTransientRecordComponentAttributeConverter.java"
    }
}