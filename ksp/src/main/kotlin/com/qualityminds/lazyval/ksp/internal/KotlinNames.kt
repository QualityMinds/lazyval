package com.qualityminds.lazyval.ksp.internal

import com.qualityminds.lazyval.naming.DotName

/**
 * Kotlin's hard keywords, the only ones that can never be used as a name without backticks. Soft keywords
 * and modifiers, such as `value` or `data`, are ordinary names wherever Lazyval writes one.
 */
private val HARD_KEYWORDS = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is",
    "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof",
    "val", "var", "when", "while")

/**
 * Spells a declared name for Kotlin source, in backticks where Kotlin requires them.
 *
 * KSP reports a property declared as `` `when` `` without its backticks, so they have to be put back.
 *
 * Not KotlinPoet's `%N`, which also escapes soft keywords: every `type.value` would turn into
 * ``type.`value` ``.
 */
internal fun String.toKotlinName(): String =
    if (this in HARD_KEYWORDS || !isPlainIdentifier()) "`$this`" else this

/** [DotName.canonicalName] for Kotlin source: a package such as `adapter.in` needs backticks as well. */
internal fun DotName.toKotlinName(): String =
    (packageName().split('.').filter { it.isNotEmpty() } + simpleNames()).joinToString(".") { it.toKotlinName() }

/** Kotlin reserves names made of underscores only. */
private fun String.isPlainIdentifier(): Boolean =
    isNotEmpty() && !first().isDigit() && all { it.isLetterOrDigit() || it == '_' } && any { it != '_' }
