package com.qualityminds.lazyval.processor

import com.qualityminds.lazyval.testkit.Approval
import com.qualityminds.lazyval.testkit.GeneratedFile
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.javaSource
import static com.qualityminds.lazyval.testkit.GeneratedFile.serviceLoader

@Title("Generator Integration - Jackson")
class ApJacksonIT extends Specification {

    public static final Dependency dependencyJackson_2_Core = new Dependency("com.fasterxml.jackson.core", "jackson-core", "2.21.2")
    public static final Dependency dependencyJackson_2_Databind = new Dependency("com.fasterxml.jackson.core", "jackson-databind", "2.21.2")
    public static final Dependency dependencyJackson_3_Core = new Dependency("tools.jackson.core", "jackson-core", "3.1.0")
    public static final Dependency dependencyJackson_3_Databind = new Dependency("tools.jackson.core", "jackson-databind", "3.1.0")
    public static final Dependency dependencyQuarkusJackson = new Dependency("io.quarkus", "quarkus-jackson", "3.34.5")

    private static final String GENERATED_FILE_NAME_2 = "LazyvalJackson2Module.java"
    private static final String GENERATED_FILE_NAME_3 = "LazyvalJacksonModule.java"
    // each module is registered for the ServiceLoader of its Jackson version
    private static final GeneratedFile SERVICES_JACKSON_2 = serviceLoader("com.fasterxml.jackson.databind.Module")
    private static final GeneratedFile SERVICES_JACKSON_3 = serviceLoader("tools.jackson.databind.JacksonModule")
    private static final String GENERATED_SERVICELOADER_JACKSON_2 = "com.fasterxml.jackson.databind.Module"
    private static final String GENERATED_SERVICELOADER_JACKSON_3 = "tools.jackson.databind.JacksonModule"

    @TempDir()
    Path projectDir

    @Shared
    def testkitJava = Testkit.java()

    void "Jackson 2.x with combined Scenarios"(){
        given: 'a compiler run with all sources'
        def scenario = Scenario.Java.combined().withDependencies(dependencyJackson_2_Databind, dependencyJackson_2_Core)

        and: 'a defined approval for source and service-loader'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/LazyvalJackson2Module.java", "approvals/jackson/LazyvalJackson2Module.java"),
                Approval.ServiceLoader.of(GENERATED_SERVICELOADER_JACKSON_2, "test.LazyvalJackson2Module")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)
    }

    void "Jackson 2.x package override by generator works as expected"(){
        given:
        def scenario = Scenario.Java.quantity()
                .withDependencies(dependencyJackson_2_Databind, dependencyJackson_2_Core)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.jackson.package", "test.custom")

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Java.Success(javaSource("test/custom/$GENERATED_FILE_NAME_2"), SERVICES_JACKSON_2)

        and: 'file is at correct package'
        testkitJava.generatedSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME_2").toFile().exists()
    }

    void "Jackson 2.x on Quarkus is registered by a separate customizer"(){
        given: 'Quarkus\' Jackson integration on the classpath'
        def scenario = Scenario.Java.combined().withDependencies(dependencyJackson_2_Databind, dependencyJackson_2_Core,
                dependencyQuarkusJackson, ApJsonbIT.dependencyJakartaInject)

        and: 'the module is the same as without Quarkus; a CDI bean of its own registers it'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/LazyvalJackson2Module.java", "approvals/jackson/LazyvalJackson2Module.java"),
                Approval.JavaSource.at("test/LazyvalJackson2ModuleCustomizer.java", "approvals/jackson/LazyvalJackson2ModuleCustomizer.java"),
                Approval.ServiceLoader.of(GENERATED_SERVICELOADER_JACKSON_2, "test.LazyvalJackson2Module")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)
    }

    void "Jackson 2.x on Quarkus skips auto-registration with #option=false"(){
        given: 'Quarkus\' Jackson integration on the classpath, so there is a customizer to leave out besides the ServiceLoader entry'
        def scenario = Scenario.Java.combined().withDependencies(dependencyJackson_2_Databind, dependencyJackson_2_Core,
                dependencyQuarkusJackson, ApJsonbIT.dependencyJakartaInject)
                .withOption(option, "false")

        and: 'only the module, the same as with registration'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/LazyvalJackson2Module.java", "approvals/jackson/LazyvalJackson2Module.java")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.jackson.register"]
    }

    void "Jackson 3.x with combined Scenarios"(){
        given:
        def scenario = Scenario.Java.combined().withDependencies(dependencyJackson_3_Databind, dependencyJackson_3_Core)

        and: 'a defined approval for source and service-loader'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/LazyvalJacksonModule.java", "approvals/jackson/LazyvalJacksonModule.java"),
                Approval.ServiceLoader.of(GENERATED_SERVICELOADER_JACKSON_3, "test.LazyvalJacksonModule")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)
    }

    void "Jackson 3.x skips auto-registration with #option=false"(){
        given:
        def scenario = Scenario.Java.combined().withDependencies(dependencyJackson_3_Databind, dependencyJackson_3_Core)
                .withOption(option, "false")

        and: 'only the module, the same as with registration, but no ServiceLoader file'
        List<Approval.ForJava> approvals = [
                Approval.JavaSource.at("test/LazyvalJacksonModule.java", "approvals/jackson/LazyvalJacksonModule.java")
        ]

        when:
        def result = testkitJava.run(projectDir, scenario, approvals)

        then:
        result == Testresult.Java.Approved.of(approvals)

        where:
        option << ["lazyval.generators.register", "lazyval.jackson.register"]
    }

    void "Jackson 3.x package override by generator works as expected"(){
        given:
        def scenario = Scenario.Java.quantity()
                .withDependencies(dependencyJackson_3_Databind, dependencyJackson_3_Core)
        and: 'generator-package is overridden'
        scenario.withOption("lazyval.jackson.package", "test.custom")

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'no warning is issued'
        result == new Testresult.Java.Success(javaSource("test/custom/$GENERATED_FILE_NAME_3"), SERVICES_JACKSON_3)

        and: 'file is at correct package'
        testkitJava.generatedSourcePath(projectDir, "test/custom/$GENERATED_FILE_NAME_3").toFile().exists()
    }

    void "every primitive payload produces a #generatedFile that compiles"(){
        given: 'one domain-primitive per primitive kind'
        def scenario = Scenario.Java.primitivePayloads().withDependencies(databind, core)

        when:
        def result = testkitJava.run(projectDir, scenario)

        then:
        result == new Testresult.Java.Success(javaSource("test/$generatedFile"), services)

        where:
        databind                     | core                     | generatedFile         | services
        dependencyJackson_2_Databind | dependencyJackson_2_Core | GENERATED_FILE_NAME_2 | SERVICES_JACKSON_2
        dependencyJackson_3_Databind | dependencyJackson_3_Core | GENERATED_FILE_NAME_3 | SERVICES_JACKSON_3
    }

    void "a char payload is passed to the matched char factory, not to its boxed overload (#generatedFile)"(){
        given: 'a char payload with of(char) and an of(Character) overload of another return type'
        def scenario = Scenario.Java.ofSingle("scenarios/edge/RecordCharFactoryOverload.java")
                .withDependencies(databind, core)

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'a call bound to of(Character) would not compile'
        result == new Testresult.Java.Success(javaSource("test/$generatedFile"), services)

        where:
        databind                     | core                     | generatedFile         | services
        dependencyJackson_2_Databind | dependencyJackson_2_Core | GENERATED_FILE_NAME_2 | SERVICES_JACKSON_2
        dependencyJackson_3_Databind | dependencyJackson_3_Core | GENERATED_FILE_NAME_3 | SERVICES_JACKSON_3
    }

    void "When Jackson 2 and 3 are active are warning is issued"(){
        given:
        def scenario = Scenario.Java.quantity()
                .withDependencies(
                        dependencyJackson_2_Databind, dependencyJackson_2_Core,
                        dependencyJackson_3_Databind, dependencyJackson_3_Core)
        def expectedWarning = "Lazyval: Both 'jackson-2' and 'jackson-3' generators are active (probably due to transitive dependencies). " +
                "This might be intentional, then ignore this warning. " +
                "Otherwise, disable via one 'lazyval.generators.disable'"
        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'no warning is issued'

        result == new Testresult.Java.Success(javaSource("test/$GENERATED_FILE_NAME_2"), javaSource("test/$GENERATED_FILE_NAME_3"),
                SERVICES_JACKSON_2, SERVICES_JACKSON_3).withWarnings(expectedWarning)
    }
}