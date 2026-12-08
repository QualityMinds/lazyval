package com.qualityminds.lazyval.testkit.internal.toolchain.kotlin

import com.qualityminds.lazyval.testkit.internal.Versions
import com.qualityminds.lazyval.testkit.internal.toolchain.JavaLibrary
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Files
import java.nio.file.Path

/**
 * The KSP loader takes what its own jars contain from there, even if its parent has it too, and everything else from
 * the parent. That keeps the pinned KSP in charge when the test classpath brings an {@code aa-embeddable} of its own,
 * while the types KSP shares with the processors still come from the parent (see "The KSP loader" in
 * {@link KotlinToolchainLoaders}).
 */
class KspClassLoaderSpec extends Specification {

    @TempDir
    Path tempDir

    URLClassLoader parent
    KspClassLoader loader

    void setup() {
        def parentDir = compile('parent', [
                'probe/Shared.java'    : 'package probe; public class Shared { public static String origin() { return "parent"; } }',
                'probe/OnlyParent.java': 'package probe; public class OnlyParent {}',
        ])
        Files.writeString(parentDir.resolve('probe/marker.txt'), 'parent')
        Files.writeString(parentDir.resolve('probe/parent-only.txt'), 'parent')

        def ownDir = compile('own', [
                'probe/Shared.java': 'package probe; public class Shared { public static String origin() { return "own"; } }',
        ])
        Files.writeString(ownDir.resolve('probe/marker.txt'), 'own')

        // the platform loader as grandparent keeps the test classpath out of it
        parent = new URLClassLoader([parentDir.toUri().toURL()] as URL[], ClassLoader.platformClassLoader)
        loader = new KspClassLoader([ownDir.toUri().toURL()] as URL[], parent)
    }

    void cleanup() {
        loader?.close()
        parent?.close()
    }

    void "A class its own jars contain comes from there, although the parent has it too"() {
        when:
        def type = loader.loadClass('probe.Shared')

        then:
        type.classLoader.is(loader)
        type.getMethod('origin').invoke(null) == 'own'
    }

    void "A class only the parent has comes from the parent, so both sides share it"() {
        expect:
        loader.loadClass('probe.OnlyParent').classLoader.is(parent)
        loader.loadClass('java.lang.String').is(String)
    }

    void "A resource its own jars contain comes from there alone"() {
        expect:
        loader.getResource('probe/marker.txt').text == 'own'
        loader.getResources('probe/marker.txt').toList()*.text == ['own']
    }

    void "A resource only the parent has comes from the parent"() {
        expect:
        loader.getResource('probe/parent-only.txt').text == 'parent'
        loader.getResources('probe/parent-only.txt').toList()*.text == ['parent']
    }

    private Path compile(String name, Map<String, String> sources) {
        def sourceDir = tempDir.resolve("$name-src")
        def paths = sources.collect { relativePath, content ->
            def file = sourceDir.resolve(relativePath)
            Files.createDirectories(file.parent)
            Files.writeString(file, content)
            file
        }
        def classes = tempDir.resolve("$name-classes")
        JavaLibrary.compile(paths, [], classes, Versions.LAZYVAL_JVM_TARGET)
        classes
    }
}
