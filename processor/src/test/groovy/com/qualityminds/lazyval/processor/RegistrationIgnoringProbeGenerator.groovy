package com.qualityminds.lazyval.processor

import com.qualityminds.lazyval.collections.NonEmptySet
import com.qualityminds.lazyval.processor.spi.Generator
import com.qualityminds.lazyval.processor.spi.GeneratorResult
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement

import java.util.stream.Stream

/**
 * Test-only generator standing in for a third-party generator that ignores {@code Context.isRegistrationEnabled()}:
 * it always registers its output in {@code META-INF/services}.
 * <p>
 * Registered in the test resources' {@code META-INF/services}, and therefore loaded by every processor run in this
 * module, but active only where a scenario includes the marker class {@code scenarios.edge.RegistrationIgnoringProbe}.
 */
class RegistrationIgnoringProbeGenerator implements Generator {

    static final String MARKER = 'scenarios.edge.RegistrationIgnoringProbe'

    @Override
    String generatorId() { 'registration-ignoring-probe' }

    @Override
    Set<String> requiredClasspath() { [MARKER] as Set }

    @Override
    Set<String> supportedOptions() { [] as Set }

    @Override
    Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Generator.Context context) {
        def provider = new GeneratorResult.Metadata('probe', 'ProbeRunnable')
        def source = '''package probe;

public final class ProbeRunnable implements Runnable {

    @Override
    public void run() {}
}
'''
        Stream.of(
                new GeneratorResult.Java(provider, source),
                new GeneratorResult.ServiceLoader(new GeneratorResult.Metadata('java.lang', 'Runnable'), provider))
    }
}
