package com.qualityminds.lazyval.processor

import com.qualityminds.lazyval.processor.spi.StockGeneratorIds
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.*

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.*

@Title("Annotation Processor")
class ApIT extends Specification {

    private static final Dependency dependencyMapstruct = new Dependency("org.mapstruct", "mapstruct", "1.6.3")
    // Only the transient-record-component scenario needs this: without an annotation that javac
    // propagates onto the component, a record has no way to declare derived state at all.
    private static final Dependency dependencyJakartaPersistence = new Dependency("jakarta.persistence", "jakarta.persistence-api", "3.2.0")
    // Spelled out rather than built from a template: reconstructing the message here would let a
    // wrong template pass its own test.
    public static final String ERROR_NO_FIELD = "Lazyval: No non-transient field found. " +
            "Lazyval requires the ValueType to have exactly one non-transient field exposed by a public accessor."
    public static final String ERROR_FIELD_WITHOUT_ACCESSOR = "Lazyval: Field 'value' has no public accessor. " +
            "Lazyval reads the payload through its accessor, which has to be public because generated code " +
            "is emitted into another package. Add a public accessor returning java.lang.String."
    public static final String ERROR_NON_PUBLIC_ACCESSOR = "Lazyval: Accessor 'value()' for field 'value' is " +
            "private and cannot be called from generated code, which is emitted into another package. " +
            "Make the accessor public."
    public static final String ERROR_NON_PUBLIC_CONSTRUCTOR = "Lazyval: Constructor " +
            "'ObjectWithPrivateConstructor(java.lang.String)' is private and cannot be called from generated code, " +
            "which is emitted into another package. " +
            "Make the constructor public, or add a public static factory method."
    public static final String ERROR_NON_PUBLIC_FACTORY = "Lazyval: Factory method " +
            "'of(java.lang.String)' is private and cannot be called from generated code, " +
            "which is emitted into another package. " +
            "Make the factory method public, or add a public constructor."
    public static final String ERROR_NON_PUBLIC_CLASS = "Lazyval: Type 'PackagePrivateObject' is " +
            "package-private and cannot be referenced from generated code, " +
            "which is emitted into another package. Make the type public."
    public static final String ERROR_NON_PUBLIC_RECORD = "Lazyval: Type 'PackagePrivateRecord' is " +
            "package-private and cannot be referenced from generated code, " +
            "which is emitted into another package. Make the type public."
    public static final String ERROR_RECORD_NO_RECONSTRUCTION = "Lazyval: Record " +
            "'RecordTransientWithoutFactory' cannot be reconstructed from its payload alone: the canonical " +
            "constructor also takes the transient component 'derivedLength'. " +
            "Add a constructor taking only java.lang.String, or a public static factory method."
    public static final String ERROR_ARRAY_PAYLOAD = "Lazyval: Payload 'value' is an array, which Lazyval " +
            "does not support: an array is mutable and has no value equality. Wrap an immutable type " +
            "instead, e.g. a hex or Base64 String for binary data, or remove @LazyValue and write the " +
            "mappings yourself."

    @TempDir()
    Path projectDir

    @Shared
    def testkitJava = Testkit.java()

    void "does not generate anything when classpath is empty"() {
        expect:
        testkitJava.run(projectDir, Scenario.Java.isbn()) == Testresult.Java.NothingGenerated.noActiveGenerator()
    }

    void "does not generate anything when generator is disabled"() {
        given:
        def scenario = Scenario.Java.isbn()
                .withDependencies(dependencyMapstruct)
                .withDisabledGenerators(StockGeneratorIds.MAPSTRUCT)

        expect:
        testkitJava.run(projectDir, scenario) == Testresult.Java.NothingGenerated.noActiveGenerator()
    }

    void "a generator's register option overrides lazyval.generators.register"() {
        given: 'registration disabled for all generators, but enabled for Bean Validation'
        def scenario = Scenario.Java.quantity()
                .withDependencies(ApBeanValidationIT.dependencyBeanValidation)
                .withOption("lazyval.generators.register", "false")
                .withOption("lazyval.beanvalidation.register", "true")

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'the extractor is registered'
        result == new Testresult.Java.Success(javaSource("test/domain/QuantityValueExtractor.java"),
                serviceLoader("jakarta.validation.valueextraction.ValueExtractor"))
    }

    void "#option=#value is reported as an error, once"() {
        given: 'two generators that both resolve the global option'
        def scenario = Scenario.Java.quantity()
                .withDependencies(dependencyJakartaPersistence, ApBeanValidationIT.dependencyBeanValidation)
                .withOption(option, value)

        expect:
        testkitJava.run(projectDir, scenario) ==
                new Testresult.Java.Failure("Lazyval: Option '$option' must be 'true' or 'false', but is '$value'.")

        where:
        option                        | value
        "lazyval.generators.register" | "yes"
        "lazyval.jpa.register"        | "off"
    }

    void "an invalid lazyval.generators.register is reported even where a generator's own option overrides it"() {
        given: 'Bean Validation, the only generator here, decides by its own option'
        def scenario = Scenario.Java.quantity()
                .withDependencies(ApBeanValidationIT.dependencyBeanValidation)
                .withOption("lazyval.generators.register", "off")
                .withOption("lazyval.beanvalidation.register", "true")

        expect:
        testkitJava.run(projectDir, scenario) == new Testresult.Java.Failure(
                "Lazyval: Option 'lazyval.generators.register' must be 'true' or 'false', but is 'off'.")
    }

    void "a generator registering in META-INF/services despite lazyval.generators.register=false is warned about"() {
        given: 'a third-party generator that ignores the option, see RegistrationIgnoringProbeGenerator'
        def scenario = Scenario.Java.of("registration-ignoring generator",
                "scenarios/java/Quantity.java", "scenarios/edge/RegistrationIgnoringProbe.java")
                .withOption("lazyval.generators.register", "false")

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'the entry is written nonetheless, since the generator decides on its output'
        result == new Testresult.Java.Success(javaSource("probe/ProbeRunnable.java"), serviceLoader("java.lang.Runnable"))
                .withWarnings("Lazyval: [registration-ignoring-probe] Registration is disabled, " +
                        "but the generator still registers 'probe.ProbeRunnable' in 'META-INF/services/java.lang.Runnable'.")
    }

    @Unroll("#other and Isbn would share #name")
    void "domain-primitives that would share a per-type member name are reported"() {
        given: 'Isbn and another type, both of which would get a member named the same in LazyvalJsonbAdapters'
        def scenario = Scenario.Java.of("member-name clash", "scenarios/java/Isbn.java", "scenarios/edge/${other}.java")
                .withDependencies(ApJsonbIT.dependencyJsonbApi)

        expect: 'reported by every generator with per-type members; JSON-B is the only active one here'
        testkitJava.run(projectDir, scenario) == new Testresult.Java.Failure("Lazyval: [jsonb] types " +
                "[scenarios.edge.$other, scenarios.java.Isbn] would share the name '$name' in the generated code; " +
                "rename one of them")

        where:
        other   | name
        'ISBN'  | 'isbnAdapter'
        // the methods are isbn_Adapter() and isbnAdapter(), but both fields are ISBN_ADAPTER
        'Isbn_' | 'ISBN_ADAPTER'
    }

    @Unroll("#scenario.name() fails with '#error'")
    void "Failing Requirement"() {
        expect:
        testkitJava.run(projectDir, scenario) == expected

        where:
        scenario                                                                    | error
        Scenario.Java.ofSingle("scenarios/failing/EnumDomainPrimitive.java")        | "Lazyval: Only records and classes are supported by Lazyval."
        Scenario.Java.ofSingle("scenarios/failing/AbstractClass.java")              | "Lazyval: Abstract class is not a valid ValueType."
        Scenario.Java.ofSingle("scenarios/failing/RecordMoreThanOneProperty.java")  | "Lazyval: Not a simple ValueType. Lazyval only supports Records with one non-transient field."
        Scenario.Java.ofSingle("scenarios/failing/ObjectMoreThanOneProperty.java")  | "Lazyval: Not a simple ValueType. Lazyval only supports Objects with one non-transient value."
        Scenario.Java.ofSingle("scenarios/failing/ObjectMultipleFactories.java")    | "Lazyval: Multiple matching factory methods with the same signature found. Please check methods:of, accidental"
        Scenario.Java.ofSingle("scenarios/failing/RecordMultipleFactories.java")    | "Lazyval: Multiple matching factory methods with the same signature found. Please check methods:of, accidental"
        // The field is right there in the source, so the error names it and is reported on the field
        // rather than on the class.
        Scenario.Java.ofSingle("scenarios/failing/ObjectMissingValueAccessor.java") | ERROR_FIELD_WITHOUT_ACCESSOR
        Scenario.Java.ofSingle("scenarios/failing/RecordWithoutProperty.java")      | "Lazyval: No record component found. Lazyval requires the ValueType to have exactly one field."
        // No state at all — nothing to name, so this one stays on the class.
        Scenario.Java.ofSingle("scenarios/failing/ObjectWithoutProperty.java")      | ERROR_NO_FIELD
        Scenario.Java.ofSingle("scenarios/failing/ObjectWithPrivateAccessor.java")  | ERROR_NON_PUBLIC_ACCESSOR
        Scenario.Java.ofSingle("scenarios/failing/ObjectWithPrivateConstructor.java") | ERROR_NON_PUBLIC_CONSTRUCTOR
        Scenario.Java.ofSingle("scenarios/failing/ObjectWithPrivateFactory.java")   | ERROR_NON_PUBLIC_FACTORY
        Scenario.Java.ofSingle("scenarios/failing/PackagePrivateObject.java")
                .withDependencies(dependencyMapstruct)                              | ERROR_NON_PUBLIC_CLASS
        Scenario.Java.ofSingle("scenarios/failing/PackagePrivateRecord.java")
                .withDependencies(dependencyMapstruct)                              | ERROR_NON_PUBLIC_RECORD
        Scenario.Java.ofSingle("scenarios/failing/RecordTransientWithoutFactory.java")
                .withDependencies(dependencyJakartaPersistence)                     | ERROR_RECORD_NO_RECONSTRUCTION
        // Shaped correctly in every other respect, so the array rule is the only one left to object.
        Scenario.Java.ofSingle("scenarios/failing/RecordArrayPayload.java")         | ERROR_ARRAY_PAYLOAD
        Scenario.Java.ofSingle("scenarios/failing/ObjectArrayPayload.java")         | ERROR_ARRAY_PAYLOAD
        expected = new Testresult.Java.Failure(error)
    }

    @Unroll("#scenario.name() #message")
    void "Edge Cases"() {
        given: 'only Mapstruct Dependency '
        scenario.withDependencies(dependencyMapstruct)

        when:
        def result = testkitJava.run(projectDir, scenario)

        then:
        result == expected

        where:
        scenario                                                               | warning
        Scenario.Java.ofSingle("scenarios/edge/ObjectValueNotFinal.java")      | "Lazyval: Value Types should be immutable, hence the payload field should be final."
        Scenario.Java.ofSingle("scenarios/edge/ObjectNotFinal.java")           | "Lazyval: Value Types should not be extendable, hence the class should be final."
        Scenario.Java.ofSingle("scenarios/edge/ObjectWithTransientField.java") | null
        // An unreachable second field must not make the type ambiguous.
        Scenario.Java.ofSingle("scenarios/edge/ObjectWithPrivateExtraField.java") | null
        expected = warning != null
                ? new Testresult.Java.Success(javaSource("test/LazyvalMapper.java")).withWarnings(warning)
                : new Testresult.Java.Success(javaSource("test/LazyvalMapper.java"))
        message = warning != null
                ? "succeeds with warning '$warning'"
                : "succeeds"
    }

    void "Warning is issued when package is not configured in any way"() {
        given:
        def scenario = Scenario.Java.quantity().withDependencies(dependencyMapstruct)
        and: 'no base-package nor generator-package is configured '
        scenario.withDisabledBasePackage()

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'warning is issued'
        def expectedWarning = "Lazyval: Neither configuration for 'lazyval.generators.basePackage' nor 'lazyval.mapstruct.package' is set. Falling back to package of first element: 'scenarios.java'"
        result == new Testresult.Java.Success(javaSource("scenarios/java/LazyvalMapper.java")).withWarnings(expectedWarning)
    }

    void "Error is issued when multiple LazyvalConfigurations are present"() {
        given:
        def scenario = Scenario.Java.of(
                "package-config-invalid",
                "scenarios/package-info.java",
                "scenarios/failing/package-info.java")
        expect:
        testkitJava.run(projectDir, scenario) == new Testresult.Java.Failure("Lazyval: Only one @LazyvalConfiguration is allowed per compilation unit.")
    }

    void "Warning is issued when @LazyvalConfiguration.externalTypes lists the same type twice"() {
        given: 'a Quantity driver to ensure generation runs, plus a package-info that lists the library type Points twice'
        def scenario = Scenario.Java.of(
                "package-config-duplicate-external",
                "scenarios/java/Quantity.java",
                "scenarios/duplicateexternal/package-info.java")
                .withJavaLibrary("scenarios/shared/Points.java")
                .withDependencies(dependencyMapstruct)

        when:
        def result = testkitJava.run(projectDir, scenario)

        then: 'the duplicate is reported once; dedup happens at the source so generators see Points only once'
        result instanceof Testresult.Java.SuccessWithWarnings
        ((Testresult.Java.SuccessWithWarnings) result).warnings().contains(
                "Lazyval: Duplicate type 'scenarios.shared.Points' in @LazyvalConfiguration.externalTypes. It will only be processed once.")
    }

    void "A JDK type cannot be an external type when javac compiles with --release"() {
        given: 'java.time.Year as an external type; the Testkit compiles with --release, as most builds do'
        def scenario = Scenario.Java.of(
                "package-config-jdk-external",
                "scenarios/java/Quantity.java",
                "scenarios/jdkexternal/package-info.java")
                .withDependencies(dependencyMapstruct)

        expect: 'ct.sym holds only the public API of JDK classes, so Year shows no backing field'
        testkitJava.run(projectDir, scenario) == new Testresult.Java.Failure(ERROR_NO_FIELD)
    }

    void "Error is issued when LazyvalConfiguration marks an local type of the current compilation unit as external"() {
        given:
        def scenario = Scenario.Java.of(
                "package-config-local-type",
                "scenarios/failing/LocalTypeAsExternal.java",
                "scenarios/failing/LocalTypeAsExternalReferenz.java")
        expect:
        testkitJava.run(projectDir, scenario) == new Testresult.Java.Failure("Lazyval: Type 'scenarios.failing.LocalTypeAsExternalReferenz' listed in @LazyvalConfiguration.externalTypes belongs to the current compilation unit. Annotate it with @LazyValue directly.")
    }
}