package com.qualityminds.lazyval.testkit.scenarios

import com.qualityminds.lazyval.testkit.dependencies.Dependency
import spock.lang.Specification

/**
 * AI evaluation finding T11: {@code ScenarioFactory.build()} merges its convenience settings into the
 * same map that {@code withOption} writes to, and it does so destructively. A user's own option for the
 * base package or the disable list is overwritten, the factory remembers what an earlier {@code build()}
 * put there, and {@code withDependencies} replaces instead of adding.
 * <p>
 * These tests intentionally fail on {@code main}; each feature documents one symptom of the finding.
 * Only {@code build().desc()} is inspected, no toolchain runs.
 */
class ScenarioFactorySpec extends Specification {

    private static final String BASE_PACKAGE = 'lazyval.generators.basePackage'
    private static final String DISABLE = 'lazyval.generators.disable'

    void "build removes base-package when disabled by the user"(){
        given:
        def factory = Scenario.Java.isbn().withDisabledBasePackage()

        expect:
        factory.build().desc().options().get(BASE_PACKAGE) == null
    }

    void "build uses the base-package override made the user"() {
        given:
        def factory = Scenario.Java.isbn()
                .withOption(BASE_PACKAGE, 'com.acme')

        expect: 'the explicit option is not replaced by the default base package'
        factory.build().desc().options().get(BASE_PACKAGE) == 'com.acme'
    }

    void "build keeps the last option-update from disabledGenerators over withOption"() {
        given:
        def factory = Scenario.Java.isbn()
                .withOption(DISABLE, 'jackson-2')
                .withDisabledGenerators('mapstruct')

        expect:
        factory.build().desc().options().get(DISABLE).split(',') ==~ ['mapstruct']
    }

    void "build keeps the last option-update from withOption over disabledGenerators"() {
        given:
        def factory = Scenario.Java.isbn()
                .withDisabledGenerators('mapstruct')
                .withOption(DISABLE, 'jackson-2')

        expect:
        factory.build().desc().options().get(DISABLE).split(',') ==~ ['jackson-2']
    }

    void "build does not change the factory it is called on"() {
        given: 'a factory that has been built once'
        def factory = Scenario.Java.isbn()
        factory.build()

        when: 'the default base package is disabled afterwards'
        factory.withDisabledBasePackage()
        def options = factory.build().desc().options()

        then: 'the second scenario carries no base package'
        !options.containsKey(BASE_PACKAGE)
    }

    void "build keeps the last dependency set"() {
        given:
        def first = new Dependency('com.example', 'first', '1.0')
        def second = new Dependency('com.example', 'second', '2.0')

        expect:
        Scenario.Java.isbn()
                .withDependencies(first)
                .withDependencies(second)
                .build().desc().dependencies() ==~ [second]
    }


}
