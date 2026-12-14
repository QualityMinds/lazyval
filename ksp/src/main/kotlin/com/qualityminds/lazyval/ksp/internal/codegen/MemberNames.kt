package com.qualityminds.lazyval.ksp.internal.codegen

import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*

// Names for the public per-type members of a generated class, such as LazyvalCassandraCodecs.isbnCodec():
// the domain-primitive's flat name in lower camel case, followed by the member's role, e.g. Codec.
// The role keeps a name clear of keywords and of the class's other members, e.g. all() or an inherited
// hashCode(), so only two types sharing a name can clash; uniqueMemberNames reports that.
// Most of these members hand out a shared instance held in a private property, named in upper snake case:
// ISBN_CODEC.

private val WORD_BOUNDARY = Regex("(?<=[a-z0-9])(?=[A-Z])")

/**
 * A shared instance in a private property, e.g. `ISBN_CODEC`, and the public `@JvmStatic` function handing it
 * out, e.g. `isbnCodec()`. Both belong to the same object.
 */
internal class SharedInstance(val property: PropertySpec, val accessor: FunSpec)

/**
 * A shared instance in a private static field, e.g. `ISBN_CODEC`, and the public static method handing it
 * out, e.g. `isbnCodec()`.
 *
 * @param role what the member hands out, in upper camel case, e.g. `Codec`
 * @param type the type both property and accessor are declared with, the framework's interface
 * @param initializer creates the instance
 */
internal fun sharedInstance(
    element: ValidatedKspGeneratorElement,
    role: String,
    type: TypeName,
    initializer: CodeBlock,
): SharedInstance {
    val name = memberName(element, role)
    val property = PropertySpec.builder(constantCase(name), type, KModifier.PRIVATE)
        .initializer(initializer)
        .build()
    val accessor = FunSpec.builder(name)
        .addAnnotation(JvmStatic::class)
        .returns(type)
        .addStatement("return %N", property)
        .build()
    return SharedInstance(property, accessor)
}

/**
 * `IdsProductId` → `idsProductIdCodec`, `URLValue` → `urlValueCodec`, `EMail` → `eMailCodec`.
 * @param role what the member hands out, in upper camel case, e.g. `Codec`
 */
internal fun memberName(element: ValidatedKspGeneratorElement, role: String): String = baseName(element) + role

/**
 * Reports every name two or more types would share — a class with duplicate members does not
 * compile — and returns whether all are unique. Grouped by the property name, which also catches flat
 * names differing only in an underscore, e.g. `IsbnX` and `Isbn_X`.
 */
internal fun uniqueMemberNames(
    elements: Iterable<ValidatedKspGeneratorElement>,
    context: Generator.Context,
    generator: Generator,
): Boolean {
    val clashes = elements.groupBy { constantCase(baseName(it)) }.filterValues { it.size > 1 }.toSortedMap()
    clashes.values.forEach { clashing ->
        context.logError(
            generator,
            "types ${clashing.map { it.name.canonicalName() }} would share the name '${baseName(clashing.first())}' " +
                "in the generated code; rename one of them"
        )
    }
    return clashes.isEmpty()
}

/** `isbnCodec` → `ISBN_CODEC`, `eMailCodec` → `E_MAIL_CODEC`. */
private fun constantCase(name: String): String = name.replace(WORD_BOUNDARY, "_").uppercase()

/**
 * The flat name with its leading capitals lowered, except for the one starting the next word:
 * `Isbn` → `isbn`, `ISBN` → `isbn`, `URLValue` → `urlValue`.
 */
private fun baseName(element: ValidatedKspGeneratorElement): String {
    val name = element.name.flatName()
    val capitals = name.takeWhile { it.isUpperCase() }.length
    val nextWord = capitals > 1 && capitals < name.length && name[capitals].isLowerCase()
    val lowered = if (nextWord) capitals - 1 else capitals
    return name.substring(0, lowered).lowercase() + name.substring(lowered)
}
