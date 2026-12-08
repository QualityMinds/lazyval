package com.acme

import com.qualityminds.lazyval.testkit.GeneratedFile.kotlinSource
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.dependencies.Dependency
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import java.nio.file.Files

class DataDrivenKotestIT : DescribeSpec({

    describe("Generator working as expected for all predefined scenarios") {
        val dependencyNeededByGenerator = Dependency("groupdId", "artifactId", "version")
        withData(
            nameFn = { "${it.name()} successfully generates classes" },
            Scenario.Kotlin.all() // <1>
        ){ scenario ->
            val tempDir = Files.createTempDirectory("test")
            val kit = Testkit.kotlin()
            scenario.withDependencies(dependencyNeededByGenerator) // <2>

            val expectedFile = "test/" + scenario.name().replace(".kt", "Gen.kt") // <3>
            val expected = Testresult.Kotlin.Success(kotlinSource(expectedFile)) // <4>
            kit.run(tempDir, scenario) shouldBe expected // <5>
        }
    }
})
