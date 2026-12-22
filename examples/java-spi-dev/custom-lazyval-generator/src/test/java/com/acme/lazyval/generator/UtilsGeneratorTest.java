package com.acme.lazyval.generator;

import com.qualityminds.lazyval.testkit.Approval;
import com.qualityminds.lazyval.testkit.Testkit;
import com.qualityminds.lazyval.testkit.Testresult;
import com.qualityminds.lazyval.testkit.scenarios.Scenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.DisplayName;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static com.qualityminds.lazyval.testkit.GeneratedFile.*;

public class UtilsGeneratorTest {

    @DisplayName("generated file compiles")
    @Test
    public void testGeneratorCompiles(@TempDir Path tempDir) {
        // GIVEN
        var kit = Testkit.java();
        var scenario = Scenario.Java.isbn();

        // WHEN
        Testresult.Java result = kit.run(tempDir, scenario);

        // THEN "test.Utils.java" has been generated and compiles
        var expected = new Testresult.Java.Success(javaSource("test/Utils.java"));
        assertEquals(expected, result);
    }

    @DisplayName("generated file compiles and matches approval")
    @Test
    public void testGeneratorApproved(@TempDir Path tempDir) {
        var kit = Testkit.java();
        // GIVEN
        var scenario = Scenario.Java.isbn();
        var approval = Approval.JavaSource.at("test/Utils.java", "approvals/Utils.java");

        // WHEN
        Testresult.Java result = kit.run(tempDir, scenario, approval);

        // THEN "test.Utils.java" has been generated, compiles and matches the approval definition
        var expected = Testresult.Java.Approved.of(approval);
        assertEquals(expected, result);
    }
}
