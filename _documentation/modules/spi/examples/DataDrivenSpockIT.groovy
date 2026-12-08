package com.acme

import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Unroll

import java.nio.file.Path

import static com.qualityminds.lazyval.testkit.GeneratedFile.javaSource

class DataDrivenSpockIT extends Specification {

    public static final Dependency DependencyNeededByGenerator = new Dependency("groupdId", "artifactId", "version")

    @TempDir()
    Path tempDir

    @Unroll("#scenario.name() successfully generates #expectedFile")
    void "Generator working as expected for all predefined scenarios"(){
        given:
        def kit = Testkit.java()
        scenario.withDependencies(DependencyNeededByGenerator) // <2>

        expect:
        kit.run(tempDir, scenario) == expected // <5>

        where:
        scenario << Scenario.Java.all() // <1>
        expectedFile = "test/" + scenario.name().replace(".java", "Gen.java") // <3>
        expected = new Testresult.Java.Success(javaSource(expectedFile)) // <4>
    }
}
