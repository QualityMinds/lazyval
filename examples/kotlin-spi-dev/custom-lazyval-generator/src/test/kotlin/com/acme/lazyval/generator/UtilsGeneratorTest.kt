package com.acme.lazyval.generator

import com.qualityminds.lazyval.testkit.Approval
import com.qualityminds.lazyval.testkit.Testkit
import com.qualityminds.lazyval.testkit.Testresult
import com.qualityminds.lazyval.testkit.scenarios.Scenario
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.DisplayName

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

import com.qualityminds.lazyval.testkit.GeneratedFile.*

class UtilsGeneratorTest {


    @DisplayName("generated file compiles")
    @Test
    fun testGeneratorCompiles(@TempDir tempDir: Path) {
        // GIVEN
        val kit = Testkit.kotlin()
        val scenario = Scenario.Kotlin.isbn()

        // WHEN
        val result: Testresult.Kotlin = kit.run(tempDir, scenario)

        // THEN "test.Utils.kt" has been generated and compiles
        val expected = Testresult.Kotlin.Success(kotlinSource("test/Utils.kt"))
        assertEquals(expected, result)
    }

    @DisplayName("generated file compiles and matches approval")
    @Test
    fun testGeneratorApproved(@TempDir tempDir: Path) {
        val kit = Testkit.kotlin()
        // GIVEN
        val scenario = Scenario.Kotlin.isbn()
        val approval = Approval.KotlinSource.at("test/Utils.kt", "approvals/Utils.kt")

        // WHEN
        val result: Testresult.Kotlin = kit.run(tempDir, scenario, approval)

        // THEN "test.Utils.kt" has been generated, compiles and matches the approval definition
        val expected = Testresult.Kotlin.Approved.of(approval)
        assertEquals(expected, result)
    }
}
