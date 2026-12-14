package com.qualityminds.lazyval.processor.internal

import com.qualityminds.lazyval.processor.spi.Generator
import spock.lang.Specification

class RegistrationSettingsSpec extends Specification {

    private static final String GLOBAL = "lazyval.generators.register"
    private static final String OWN = "lazyval.jpa.register"

    List<String> errors = []

    void "registration is #expected with #options"() {
        expect:
        settings(options).isEnabled(generatorWith(OWN)) == expected
        errors.isEmpty()

        where:
        options                             || expected
        [:]                                 || true
        [(GLOBAL): "false"]                 || false
        [(GLOBAL): "false", (OWN): "true"]  || true
        [(GLOBAL): "true", (OWN): " FALSE"] || false
    }

    void "#options is reported, and counts as not set"() {
        when:
        def enabled = settings(options).isEnabled(generatorWith(OWN))

        then:
        enabled == expected
        errors == [error.toString()]

        where:
        options                          || expected | error
        // javac passes -Akey and -Akey= as a null value
        [(GLOBAL): null]                 || true     | "Option '$GLOBAL' must be 'true' or 'false', but has no value."
        [(OWN): null, (GLOBAL): "false"] || false    | "Option '$OWN' must be 'true' or 'false', but has no value."
        [(GLOBAL): ""]                   || true     | "Option '$GLOBAL' must be 'true' or 'false', but has no value."
        [(GLOBAL): "yes"]                || true     | "Option '$GLOBAL' must be 'true' or 'false', but is 'yes'."
        // validated even though the generator's own option decides
        [(GLOBAL): "off", (OWN): "true"] || true     | "Option '$GLOBAL' must be 'true' or 'false', but is 'off'."
    }

    void "an invalid option is reported once, not once per generator resolving it"() {
        given:
        def registration = settings([(GLOBAL): null])

        when:
        registration.isEnabled(generatorWith(OWN))
        registration.isEnabled(generatorWith("lazyval.beanvalidation.register"))

        then:
        errors.size() == 1
    }

    private RegistrationSettings settings(Map<String, String> options) {
        new RegistrationSettings(options, { String error -> errors << error })
    }

    private Generator generatorWith(String option) {
        Stub(Generator) { registrationOption() >> Optional.of(option) }
    }
}
