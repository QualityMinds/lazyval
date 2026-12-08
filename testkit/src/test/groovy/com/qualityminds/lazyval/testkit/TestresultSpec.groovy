package com.qualityminds.lazyval.testkit

import org.eclipse.collections.api.factory.Lists
import spock.lang.Specification

import static com.qualityminds.lazyval.testkit.GeneratedFile.javaSource
import static com.qualityminds.lazyval.testkit.GeneratedFile.kotlinSource
import static com.qualityminds.lazyval.testkit.GeneratedFile.resource
import static com.qualityminds.lazyval.testkit.GeneratedFile.serviceLoader

/**
 * What a result says about a run, and what its expectations compare
 * (<a href="https://github.com/QualityMinds/lazyval/issues/189">#189</a>): files by kind and path, and warnings also
 * when nothing was generated.
 */
class TestresultSpec extends Specification {

    void "files of the same name in different packages are told apart"() {
        expect:
        new Testresult.Java.Success(javaSource('test/a/Dup.java'), javaSource('test/b/Dup.java')) !=
                new Testresult.Java.Success(javaSource('com/oops/Dup.java'), javaSource('com/oops/again/Dup.java'))
    }

    void "a file is told apart by its kind"() {
        expect:
        javaSource('test/X') != resource('test/X')
        kotlinSource('test/X.kt') != javaSource('test/X.kt')
    }

    void "the order of the files does not matter"() {
        expect:
        new Testresult.Kotlin.Success(kotlinSource('b/B.kt'), javaSource('a/A.java')) ==
                new Testresult.Kotlin.Success([javaSource('a/A.java'), kotlinSource('b/B.kt')])
    }

    void "a generated file equals its expectation, whatever its content"() {
        expect:
        new GeneratedFile(GeneratedFile.Kind.JAVA_SOURCE, 'a/A.java', 'class A {}') == javaSource('a/A.java')
        new GeneratedFile(GeneratedFile.Kind.JAVA_SOURCE, 'a/A.java', 'class A {}').hashCode() == javaSource('a/A.java').hashCode()
    }

    void "a file reads as the factory call of its expectation, without content"() {
        expect:
        new GeneratedFile(GeneratedFile.Kind.RESOURCE, 'META-INF/x', 'content').toString() == 'resource(META-INF/x)'
        serviceLoader('com.acme.Spi') == resource('META-INF/services/com.acme.Spi')
    }

    void "the content of a file the run generated is available"() {
        given:
        def result = new Testresult.Java.Success(new GeneratedFile(GeneratedFile.Kind.JAVA_SOURCE, 'a/A.java', 'class A {}'))

        expect:
        result.content(javaSource('a/A.java')) == 'class A {}'
    }

    void "asking for the content of a file the run did not generate names those it did"() {
        given:
        def result = new Testresult.Java.Success(new GeneratedFile(GeneratedFile.Kind.JAVA_SOURCE, 'a/A.java', 'class A {}'))

        when:
        result.content(javaSource('b/A.java'))

        then:
        def e = thrown(IllegalArgumentException)
        e.message == 'javaSource(b/A.java) was not generated; the run generated [javaSource(a/A.java)]'
    }

    void "an expectation has no content to give"() {
        when:
        new Testresult.Java.Success(javaSource('a/A.java')).content(javaSource('a/A.java'))

        then:
        thrown(IllegalStateException)
    }

    void "a run that generated nothing keeps its warnings, and they count"() {
        expect:
        new Testresult.Kotlin.NothingGenerated('Skipped Locale') != new Testresult.Kotlin.NothingGenerated()
        new Testresult.Kotlin.NothingGenerated() == new Testresult.Kotlin.NothingGenerated(Lists.immutable.empty())
        new Testresult.Kotlin.NothingGenerated('Skipped Locale').warnings().toList() == ['Skipped Locale']
    }

    void "the expectation for a run without active generator carries the warning Lazyval issues for it"() {
        expect: 'ApIT and KspIT check it against what the processors really warn'
        Testresult.Java.NothingGenerated.noActiveGenerator().warnings().toList() ==
                Testresult.Kotlin.NothingGenerated.noActiveGenerator().warnings().toList()
        Testresult.Java.NothingGenerated.noActiveGenerator() != new Testresult.Java.NothingGenerated()
    }

    void "a success with warnings is the success expectation with its warnings"() {
        expect:
        new Testresult.Java.Success(javaSource('a/A.java')).withWarnings('careful') ==
                new Testresult.Java.SuccessWithWarnings(Lists.immutable.of(javaSource('a/A.java')), Lists.immutable.of('careful'))
    }

    void "an approved expectation names the files of its approvals by kind"() {
        given:
        List<Approval.ForKotlin> approvals = [
                Approval.JavaSource.of('a/A.java', ''),
                Approval.KotlinSource.of('a/B.kt', ''),
                Approval.Resource.of('META-INF/lazyval.properties', ''),
                Approval.ServiceLoader.of('com.acme.Spi', 'com.acme.Impl'),
        ]

        expect:
        Testresult.Kotlin.Approved.of(approvals).generatedFiles().toList() == [
                javaSource('a/A.java'),
                kotlinSource('a/B.kt'),
                resource('META-INF/lazyval.properties'),
                serviceLoader('com.acme.Spi'),
        ]
    }

    void "an expectation built from file names fails, saying what to write instead"() {
        when:
        new Testresult.Java.Success(['Dup.java'])

        then:
        def e = thrown(IllegalArgumentException)
        e.message.contains("got String 'Dup.java'; name each file with GeneratedFile.javaSource")
    }
}
