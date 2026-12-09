package com.qualityminds.lazyval.testkit.scenarios

import com.qualityminds.lazyval.testkit.internal.Versions
import spock.lang.Specification

/**
 * Pins the range of {@link ScenarioFactory#withJvmTarget(int)}: from Lazyval's baseline up to the JDK whose javac
 * runs the scenario. Needs no toolchain, since the descriptor checks it.
 */
class ScenarioJvmTargetSpec extends Specification {

    private static final int BASELINE = Versions.LAZYVAL_JVM_TARGET

    void "A scenario targets Lazyval's baseline unless it sets another target"() {
        expect:
        Scenario.Java.isbn().build().desc().jvmTarget() == BASELINE
        Scenario.Kotlin.isbn().build().desc().jvmTarget() == BASELINE
    }

    void "The last target set wins"() {
        expect:
        Scenario.Java.isbn().withJvmTarget(Runtime.version().feature()).withJvmTarget(BASELINE).build().desc().jvmTarget() == BASELINE
    }

    void "The JDK running the tests is the highest target"() {
        given:
        def runningJdk = Runtime.version().feature()

        expect:
        Scenario.Java.isbn().withJvmTarget(runningJdk).build().desc().jvmTarget() == runningJdk

        when:
        Scenario.Java.isbn().withJvmTarget(runningJdk + 1).build()

        then:
        def e = thrown(IllegalArgumentException)
        e.message == "JVM target ${runningJdk + 1} is newer than the JDK running the tests (${runningJdk}), whose javac cannot compile for it"
    }

    void "A target below Lazyval's baseline is rejected"() {
        when:
        Scenario.Kotlin.isbn().withJvmTarget(BASELINE - 1).build()

        then:
        def e = thrown(IllegalArgumentException)
        e.message == "JVM target ${BASELINE - 1} is below Lazyval's baseline ${BASELINE}, which is the lowest Java version Lazyval supports"
    }
}
