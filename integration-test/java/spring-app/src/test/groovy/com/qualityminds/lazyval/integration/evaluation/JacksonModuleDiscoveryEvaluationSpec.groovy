package com.qualityminds.lazyval.integration.evaluation

import com.qualityminds.lazyval.integration.LazyvalJacksonModule
import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.otherjar.LazyvalJacksonModule as OtherJarLazyvalJacksonModule
import com.qualityminds.lazyval.otherjar.Sku
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title
import tools.jackson.databind.JacksonModule
import tools.jackson.databind.json.JsonMapper

import java.nio.file.Files
import java.nio.file.Path

/**
 * Documents AI evaluation finding P5 (GitHub issue "Evaluation: processor", label evaluation); the features
 * intentionally fail on main.
 * <p>
 * Two jars of one application (e.g. two domain modules of a modulith) each generate a Jackson module into a package
 * of their own and list it in their {@code META-INF/services}. {@code ServiceLoader} finds both modules — they are
 * distinct classes — but both name themselves {@code "LazyvalJacksonModule"}, and that explicit name is a
 * {@code SimpleModule}'s registration id. Jackson 3 keeps the module added last, so whichever jar comes first on the
 * class path loses, and its types silently fall back to bean serialization ({@code {"value":…}}). Every module found
 * has to take effect, in either class-path order.
 * <p>
 * Complements {@code JacksonModuleIdentityEvaluationSpec}, which adds the modules by hand: this one goes through
 * {@code findAndAddModules()}, the way Spring Boot registers them. The other jar is
 * {@link com.qualityminds.lazyval.otherjar}; its services entry is added by a class loader of this spec only.
 */
@Title("Evaluation P5 - Jackson modules of two jars found by ServiceLoader")
class JacksonModuleDiscoveryEvaluationSpec extends Specification {

    @TempDir
    Path otherJar

    def "P5 the Lazyval modules of two jars both take effect through findAndAddModules() when #order"() {
        given:
        def classLoader = withServiceEntry(otherJar, JacksonModule.name, OtherJarLazyvalJacksonModule, otherJarFirst)

        when:
        def found = ServiceLoader.load(JacksonModule, classLoader).stream().map { it.type() }.toList()
        def mapper = JsonMapper.builder().findAndAddModules(classLoader).build()

        then: 'ServiceLoader finds both modules, so the loss is not on the class path'
        found.containsAll([LazyvalJacksonModule, OtherJarLazyvalJacksonModule])

        and: 'each module serializes its own domain-primitive as a scalar'
        mapper.writeValueAsString(Isbn.parse('978-3-16-148410-0')) == '"978-3-16-148410-0"'
        mapper.writeValueAsString(new Sku('ABC-1234')) == '"ABC-1234"'

        where:
        order                                         | otherJarFirst
        "this module's jar is first on the class path" | false
        "the other jar is first on the class path"     | true
    }

    /**
     * The class path of this module plus one more services entry, standing for the {@code META-INF/services} file
     * of another jar, listed before or after the entries already on the class path.
     */
    static ClassLoader withServiceEntry(Path jarRoot, String service, Class<?> provider, boolean listedFirst) {
        String resource = 'META-INF/services/' + service
        Path file = jarRoot.resolve(resource)
        Files.createDirectories(file.parent)
        Files.writeString(file, provider.name + '\n')
        URL entry = file.toUri().toURL()
        return new ClassLoader(provider.classLoader) {
            @Override
            Enumeration<URL> getResources(String name) throws IOException {
                List<URL> onClassPath = Collections.list(super.getResources(name))
                if (name != resource) {
                    return Collections.enumeration(onClassPath)
                }
                return Collections.enumeration(listedFirst ? [entry] + onClassPath : onClassPath + [entry])
            }
        }
    }
}
