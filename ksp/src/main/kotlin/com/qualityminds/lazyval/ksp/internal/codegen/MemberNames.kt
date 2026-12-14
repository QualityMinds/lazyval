package com.qualityminds.lazyval.ksp.internal.codegen

import com.google.devtools.ksp.getVisibility
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.Visibility
import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*

// Names for the public per-type members of a generated class, such as LazyvalCassandraCodecs.isbnCodec():
// the domain-primitive's flat name in lower camel case, followed by the member's role, e.g. Codec.
// The role keeps a name clear of keywords and of the class's other members, e.g. all() or an inherited
// hashCode(), so only the members of different types can clash; uniqueMemberNames reports that.
// Most of these members hand out a shared instance held in a private property, named in upper snake case:
// ISBN_CODEC, of a private nested class named after the flat name: IsbnCodec.
// An accessor is internal for an internal domain-primitive, as a public one can't expose its type.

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
        .visibleAs(element)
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
 * The private nested class implementing a member: `Ids.ProductId` → `IdsProductIdCodec`.
 * @param role what the class implements, in upper camel case, e.g. `Codec`
 */
internal fun memberClassName(element: ValidatedKspGeneratorElement, role: String): String =
    element.name.flatName() + role

/**
 * Makes an accessor `internal` when the domain-primitive, or a class enclosing it, is: a public function can't
 * expose an internal type.
 */
internal fun FunSpec.Builder.visibleAs(element: ValidatedKspGeneratorElement): FunSpec.Builder = apply {
    val internal = generateSequence<KSDeclaration>(element.element) { it.parentDeclaration }
        .any { it.getVisibility() == Visibility.INTERNAL }
    if (internal) addModifiers(KModifier.INTERNAL)
}

/**
 * Reports every name the members of two or more types would share, for members with a shared instance of a nested
 * class, and returns whether all are unique: a class with duplicate members does not compile. Each of the three
 * names is checked, as each can clash on its own: `Isbn` and `Isbn_` share only the property `ISBN_CODEC`, and
 * `IsbnRedis` with `ReadConverter` shares all three names with `Isbn` and `RedisReadConverter`.
 *
 * @param roles the roles of the members, of all classes the generator writes them to; checked together, they would
 * only report a clash across two classes for a role ending in one of the other class
 */
internal fun uniqueMemberNames(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    context: Generator.Context,
    generator: Generator,
): Boolean = reportClashes(elements, roles, withProperties = true, context, generator)

/**
 * Like [uniqueMemberNames], for accessors building a new instance of a nested class per call, without a property.
 */
internal fun uniqueMemberNamesWithoutProperties(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    context: Generator.Context,
    generator: Generator,
): Boolean = reportClashes(elements, roles, withProperties = false, context, generator)

private fun reportClashes(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    withProperties: Boolean,
    context: Generator.Context,
    generator: Generator,
): Boolean {
    // each name to the types whose members would get it, one map per namespace
    val accessors = sortedMapOf<String, MutableSet<String>>()
    val classes = sortedMapOf<String, MutableSet<String>>()
    val properties = sortedMapOf<String, MutableSet<String>>()
    for (element in elements) {
        val type = element.name.canonicalName()
        for (role in roles) {
            accessors.getOrPut(memberName(element, role)) { sortedSetOf() } += type
            classes.getOrPut(memberClassName(element, role)) { sortedSetOf() } += type
            if (withProperties) properties.getOrPut(constantCase(memberName(element, role))) { sortedSetOf() } += type
        }
    }
    val reported = mutableSetOf<Set<String>>()
    // accessors first: a clash is reported by the name users call
    listOf(accessors, classes, properties).forEach { names ->
        names.forEach { (name, types) ->
            if (types.size > 1 && reported.add(types)) {
                context.logError(
                    generator,
                    "types $types would share the name '$name' in the generated code; rename one of them"
                )
            }
        }
    }
    return reported.isEmpty()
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
