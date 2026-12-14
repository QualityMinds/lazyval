package com.qualityminds.lazyval.processor.internal;

import com.qualityminds.lazyval.processor.spi.Generator;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Resolves whether a generator registers its output: its own {@link Generator#registrationOption()} if set, else
 * the global {@value LazyvalEnvironment#REGISTER}, else {@code true}.
 * <p>
 * An option set to anything but {@code true} or {@code false}, or given without a value, is reported as an error and
 * counts as not set. Each such option is reported once, not once per generator resolving it.
 */
final class RegistrationSettings {

    private final Map<String, String> options;
    private final Consumer<String> reportError;
    private final Set<String> reportedInvalidOptions = new HashSet<>();

    RegistrationSettings(Map<String, String> options, Consumer<String> reportError) {
        this.options = Objects.requireNonNull(options);
        this.reportError = Objects.requireNonNull(reportError);
    }

    boolean isEnabled(Generator generator) {
        // parsed even when the generator's own option overrides it, so that an invalid value is still reported
        Optional<Boolean> global = booleanOption(LazyvalEnvironment.REGISTER);
        return registrationOption(generator).flatMap(this::booleanOption)
                .or(() -> global)
                .orElse(true);
    }

    /** The generator's registration option, guarding against external generators returning {@code null}. */
    static Optional<String> registrationOption(Generator generator) {
        // external generators might not use JSpecify tooling, so a null is possible
        //noinspection ConstantValue
        return Objects.requireNonNullElse(generator.registrationOption(), Optional.empty());
    }

    private Optional<Boolean> booleanOption(String key) {
        if (!options.containsKey(key)) {
            return Optional.empty();
        }
        // javac passes -Akey and -Akey= as a null value
        String raw = options.get(key);
        if (raw != null && "true".equalsIgnoreCase(raw.trim())) {
            return Optional.of(true);
        }
        if (raw != null && "false".equalsIgnoreCase(raw.trim())) {
            return Optional.of(false);
        }
        if (reportedInvalidOptions.add(key)) {
            reportError.accept(raw == null || raw.isBlank()
                    ? "Option '%s' must be 'true' or 'false', but has no value.".formatted(key)
                    : "Option '%s' must be 'true' or 'false', but is '%s'.".formatted(key, raw));
        }
        return Optional.empty();
    }
}
