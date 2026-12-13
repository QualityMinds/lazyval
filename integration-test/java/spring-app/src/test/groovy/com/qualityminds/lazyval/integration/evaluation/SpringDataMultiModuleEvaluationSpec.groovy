package com.qualityminds.lazyval.integration.evaluation

import com.qualityminds.lazyval.integration.boundary.persistence.LazyvalSpringDataConfiguration
import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.otherjar.LazyvalSpringDataConfiguration as OtherJarLazyvalSpringDataConfiguration
import com.qualityminds.lazyval.otherjar.Sku
import org.springframework.beans.factory.support.BeanNameGenerator
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor
import org.springframework.context.annotation.AnnotationBeanNameGenerator
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator
import org.springframework.core.type.filter.AssignableTypeFilter
import org.springframework.data.mongodb.core.convert.MongoCustomConversions
import spock.lang.Specification
import spock.lang.Title

/**
 * Documents AI evaluation finding P5 (GitHub issue "Evaluation: processor", label evaluation); the features
 * intentionally fail on main.
 * <p>
 * Two jars of one application (e.g. two domain modules of a modulith) each generate a
 * {@code LazyvalSpringDataConfiguration} into a package of their own. Component-scanned together — the way Spring
 * Boot picks them up when both packages sit below the application class — they clash three times:
 * <ol>
 *     <li>A scanned bean is named after its simple class name, so both configurations are
 *     {@code lazyvalSpringDataConfiguration}: {@code ConflictingBeanDefinitionException}.</li>
 *     <li>A store has exactly one {@code *CustomConversions} bean, injected by Spring Data and Boot
 *     ({@code mongoMappingContext}, {@code mappingMongoConverter}). Both configurations declare
 *     {@code @ConditionalOnMissingBean mongoCustomConversions}, so the first one registered wins and the converters of
 *     the other jar are silently missing. Renaming the beans does not help (the condition matches the type), and
 *     dropping the condition ends in {@code NoUniqueBeanDefinitionException}: the converters have to be merged.</li>
 *     <li>Both declare the unconditional static bean {@code lazyvalRedisSimpleTypes}; with bean definition overriding
 *     disabled, as Spring Boot does by default, that fails the start.</li>
 * </ol>
 * Each feature isolates one clash. The context is a plain one with lazy initialization, so no store is needed; the
 * other jar is {@link com.qualityminds.lazyval.otherjar}.
 */
@Title("Evaluation P5 - Spring Data configurations of two jars in one application")
class SpringDataMultiModuleEvaluationSpec extends Specification {

    private static final List<Class<?>> BOTH = [LazyvalSpringDataConfiguration, OtherJarLazyvalSpringDataConfiguration]

    def "P5 the Spring Data configurations of two jars can be component-scanned together"() {
        when: 'on main, both are named lazyvalSpringDataConfiguration: ConflictingBeanDefinitionException'
        def context = scanned(BOTH, AnnotationBeanNameGenerator.INSTANCE, true)
        context.refresh()

        then:
        noExceptionThrown()

        cleanup:
        context?.close()
    }

    def "P5 the one MongoCustomConversions holds the converters of both jars when #order"() {
        given: 'fully-qualified names for the configurations themselves, as for @Import, keep the first clash out of the way'
        def context = scanned(configurations, FullyQualifiedAnnotationBeanNameGenerator.INSTANCE, true)
        context.refresh()

        when: 'the single bean Spring Data and Boot inject'
        def conversions = context.getBean(MongoCustomConversions)

        then: "each jar's domain-primitive keeps its converter"
        conversions.hasCustomWriteTarget(Isbn)
        conversions.hasCustomWriteTarget(Sku)

        cleanup:
        context?.close()

        where:
        order                                          | configurations
        "this module's configuration is scanned first" | BOTH
        "the other jar's configuration is scanned first" | BOTH.reverse()
    }

    def "P5 the Spring Data configurations of two jars start with bean definition overriding disabled, as in Spring Boot"() {
        given: 'fully-qualified names for the configurations themselves keep the first clash out of the way'
        def context = scanned(BOTH, FullyQualifiedAnnotationBeanNameGenerator.INSTANCE, false)

        when: 'on main, both declare the static bean lazyvalRedisSimpleTypes: BeanDefinitionOverrideException'
        context.refresh()

        then:
        noExceptionThrown()

        cleanup:
        context?.close()
    }

    /**
     * A plain context with the given configurations component-scanned, each from its own package and in the given
     * order, as a scan of the application's base package would find them.
     */
    private static AnnotationConfigApplicationContext scanned(List<Class<?>> configurations, BeanNameGenerator beanNames,
                                                              boolean allowBeanDefinitionOverriding) {
        def context = new AnnotationConfigApplicationContext()
        context.allowBeanDefinitionOverriding = allowBeanDefinitionOverriding
        // only the beans a feature asks for are created, so jdbcCustomConversions needs no JdbcDialect
        context.addBeanFactoryPostProcessor(new LazyInitializationBeanFactoryPostProcessor())
        configurations.each { configuration ->
            def scanner = new ClassPathBeanDefinitionScanner(context, false)
            scanner.beanNameGenerator = beanNames
            scanner.addIncludeFilter(new AssignableTypeFilter(configuration))
            scanner.scan(configuration.packageName)
        }
        return context
    }
}
