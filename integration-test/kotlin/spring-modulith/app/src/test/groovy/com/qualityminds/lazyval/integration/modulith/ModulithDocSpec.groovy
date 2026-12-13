package com.qualityminds.lazyval.integration.modulith

import com.tngtech.archunit.core.domain.JavaClass
import org.springframework.modulith.core.ApplicationModules
import org.springframework.modulith.docs.Documenter
import org.springframework.modulith.docs.Documenter.DiagramOptions
import spock.lang.Shared
import spock.lang.Specification

class ModulithDocSpec extends Specification {

    /**
     * {@link LazyvalSpringDataConfiguration} registers the converters of all modules by hand and therefore reaches into
     * their internals. That's on purpose, so it is left out of the analysis.
     */
    @Shared
    ApplicationModules modules = ApplicationModules.of(SpringApplication.class,
            JavaClass.Predicates.equivalentTo(LazyvalSpringDataConfiguration.class))

    def "detects the modules from all jars"() {
        expect:
        modules*.identifier*.toString() as Set == ['inventory', 'order'] as Set
    }

    def "module dependencies are valid"() {
        when:
        modules.verify()

        then:
        noExceptionThrown()
    }

    def "writes module diagram"() {
        given:
        def options = DiagramOptions.defaults()
                .withElementsWithoutRelationships(DiagramOptions.ElementsWithoutRelationships.VISIBLE)

        when:
        new Documenter(modules).writeModulesAsPlantUml(options).writeAggregatingDocument()

        then:
        noExceptionThrown()
    }
}
