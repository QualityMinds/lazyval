package com.qualityminds.lazyval.ksp.internal

import com.qualityminds.lazyval.ksp.spi.Generator

/**
 * Resolves whether a generator registers its output: its own [Generator.registrationOption] if set, else the
 * global [LazyvalKspEnvironment.REGISTER], else `true`.
 *
 * An option set to anything but `true` or `false`, or given without a value, is reported as an error and counts
 * as not set. Each such option is reported once, not once per generator resolving it.
 */
internal class RegistrationSettings(
    private val options: Map<String, String>,
    private val reportError: (String) -> Unit,
) {

    private val reportedInvalidOptions = mutableSetOf<String>()

    fun isEnabled(generator: Generator): Boolean {
        // parsed even when the generator's own option overrides it, so that an invalid value is still reported
        val global = booleanOption(LazyvalKspEnvironment.REGISTER)
        return generator.registrationOption()?.let { booleanOption(it) } ?: global ?: true
    }

    private fun booleanOption(key: String): Boolean? {
        if (key !in options) return null
        // a build tool may pass an option without a value as null, despite the map's type
        val raw: String? = options[key]
        return when {
            raw?.trim().equals("true", ignoreCase = true) -> true
            raw?.trim().equals("false", ignoreCase = true) -> false
            else -> {
                if (reportedInvalidOptions.add(key)) {
                    reportError(
                        if (raw.isNullOrBlank()) "Option '$key' must be 'true' or 'false', but has no value."
                        else "Option '$key' must be 'true' or 'false', but is '$raw'."
                    )
                }
                null
            }
        }
    }
}
