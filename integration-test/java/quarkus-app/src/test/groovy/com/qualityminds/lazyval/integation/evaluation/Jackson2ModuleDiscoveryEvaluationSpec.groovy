package com.qualityminds.lazyval.integation.evaluation

import com.fasterxml.jackson.databind.Module
import com.fasterxml.jackson.databind.ObjectMapper
import com.qualityminds.lazyval.integration.LazyvalJackson2Module
import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.otherjar.LazyvalJackson2Module as OtherJarLazyvalJackson2Module
import com.qualityminds.lazyval.otherjar.Sku
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.Executable
import org.junit.jupiter.api.io.TempDir

import java.nio.file.Files
import java.nio.file.Path

import static org.junit.jupiter.api.Assertions.assertAll
import static org.junit.jupiter.api.Assertions.assertEquals
import static org.junit.jupiter.api.Assertions.assertTrue

/**
 * Documents AI evaluation finding P5 (GitHub issue "Evaluation: processor", label evaluation); the tests
 * intentionally fail on main.
 * <p>
 * The Jackson 2 counterpart of {@code JacksonModuleDiscoveryEvaluationSpec} in {@code spring-app}: two jars of one
 * application each generate a Jackson 2 module into a package of their own and list it in their
 * {@code META-INF/services}. {@code ServiceLoader} finds both, but both name themselves
 * {@code "LazyvalJackson2Module"}, and Jackson 2 skips a module whose registration id is already registered
 * ({@code IGNORE_DUPLICATE_MODULE_REGISTRATIONS}, on by default). So the jar that comes second on the class path
 * loses — the opposite order from Jackson 3 — and its types silently fall back to bean serialization. Every module
 * found has to take effect, in either class-path order.
 * <p>
 * A plain JUnit test, as this module has no Spock. The other jar is {@link com.qualityminds.lazyval.otherjar}; its
 * services entry is added by a class loader of this test only.
 */
@DisplayName("Evaluation P5 - Jackson 2 modules of two jars found by ServiceLoader")
class Jackson2ModuleDiscoveryEvaluationSpec {

    @Test
    @DisplayName("P5 the Lazyval Jackson 2 modules of two jars both take effect through findModules() when this module's jar is first on the class path")
    void bothModulesTakeEffectWhenThisJarIsFirst(@TempDir Path otherJar) {
        assertBothModulesTakeEffect(otherJar, false)
    }

    @Test
    @DisplayName("P5 the Lazyval Jackson 2 modules of two jars both take effect through findModules() when the other jar is first on the class path")
    void bothModulesTakeEffectWhenTheOtherJarIsFirst(@TempDir Path otherJar) {
        assertBothModulesTakeEffect(otherJar, true)
    }

    private static void assertBothModulesTakeEffect(Path otherJar, boolean otherJarFirst) {
        def classLoader = withServiceEntry(otherJar, Module.name, OtherJarLazyvalJackson2Module, otherJarFirst)
        List<Module> found = ObjectMapper.findModules(classLoader)
        def mapper = new ObjectMapper().registerModules(found)

        // ServiceLoader finds both modules, so the loss is not on the class path
        def foundTypes = found*.getClass()
        assertTrue(foundTypes.containsAll([LazyvalJackson2Module, OtherJarLazyvalJackson2Module]), "found: $foundTypes".toString())

        // each module serializes its own domain-primitive as a scalar
        assertAll(
                { assertEquals('"978-3-16-148410-0"', mapper.writeValueAsString(Isbn.parse('978-3-16-148410-0'))) } as Executable,
                { assertEquals('"ABC-1234"', mapper.writeValueAsString(new Sku('ABC-1234'))) } as Executable)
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
