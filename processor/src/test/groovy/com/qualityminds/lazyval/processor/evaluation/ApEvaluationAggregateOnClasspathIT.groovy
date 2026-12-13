package com.qualityminds.lazyval.processor.evaluation

import com.qualityminds.lazyval.processor.ApJacksonIT
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title

import java.nio.file.Path

/**
 * AI evaluation finding P5 (GitHub issue "Evaluation: processor", label evaluation): aggregates have fixed simple
 * names in the configured package, so two modules built with the same {@code lazyval.generators.basePackage} — easily
 * set once in a parent POM — generate the same FQNs ({@code LazyvalJacksonModule}, {@code LazyvalMongoCodecs},
 * {@code LazyvalSpringDataConfiguration}, ...). Javac compiles a generated source over a class of the same name on
 * the class path without a word, and at runtime only the class that comes first on the class path exists: the other
 * module's aggregate is dead, and its {@code META-INF/services} entry resolves to the winner.
 * <p>
 * Here a shared kernel, compiled on its own, already contains {@code test.LazyvalJacksonModule}, and the module
 * depending on it generates its own {@code test.LazyvalJacksonModule}. This specification intentionally fails on
 * main; it documents the finding until it is fixed. Expected: a Lazyval error naming the class, at compile time.
 * <p>
 * Covers modules that depend on each other only: sibling modules that never see each other at compile time meet in
 * the application alone. A fix also has to leave the module's own earlier output alone, which incremental builds
 * put on the class path as well.
 */
@Title("Evaluation P5 - an aggregate whose FQN is already on the class path")
class ApEvaluationAggregateOnClasspathIT extends Specification {

    @TempDir()
    Path projectDir

    @Shared
    def testkitJava = Testkit.java()

    void "P5 an aggregate whose FQN already exists on the class path is reported instead of shadowing it"() {
        given: 'the kernel built with the same base package as this module, which uses the Testkit default "test"'
        def scenario = Scenario.Java.isbn()
                .withDependencies(ApJacksonIT.dependencyJackson_3_Core, ApJacksonIT.dependencyJackson_3_Databind)
                .withJavaLibrary(
                        "scenarios/evaluation/p5/kernel/Sku.java",
                        "scenarios/evaluation/p5/kernel/LazyvalJacksonModule.java")

        when: 'on main, test.LazyvalJacksonModule is generated again and compiles'
        def result = testkitJava.run(projectDir, scenario)

        then:
        result instanceof Testresult.Java.Failure
        (result as Testresult.Java.Failure).errors().any {
            it.startsWith("Lazyval:") && it.contains("test.LazyvalJacksonModule")
        }
    }
}
