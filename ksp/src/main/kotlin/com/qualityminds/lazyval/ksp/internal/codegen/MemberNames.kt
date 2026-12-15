package com.qualityminds.lazyval.ksp.internal.codegen

import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*

// Names for the public per-type members of a generated class, such as LazyvalCassandraCodecs.ISBN_CODEC.
// Most of these members are a shared instance in a public property, named in upper snake case like the frameworks'
// own, e.g. TypeCodecs.TEXT: the domain-primitive's flat name followed by the member's role, e.g. Codec. The instance
// is of a private nested class named after the flat name: IsbnCodec. MongoDB's are functions instead, in lower camel
// case. The role keeps a name clear of keywords and of the class's other members, so only the members of different
// types can clash; uniqueMemberNames and uniqueMemberFunctionNames report that.
// A member is internal for an internal domain-primitive, as a public one can't expose its type: see visibleAs.

// before a capital following a lower-case letter or digit, and before the capital starting a word after an acronym
private val WORD_BOUNDARY = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")

/**
 * A shared instance in a public `@JvmField` property, e.g. `ISBN_CODEC`, so that Java sees a static field of the
 * same name. To be added to an object, or a companion object.
 *
 * @param role what the property holds, in upper camel case, e.g. `Codec`
 * @param type the type the property is declared with, the framework's interface
 * @param initializer creates the instance
 */
internal fun sharedInstance(
    element: ValidatedKspGeneratorElement,
    role: String,
    type: TypeName,
    initializer: CodeBlock,
): PropertySpec = PropertySpec.builder(memberPropertyName(element, role), type)
    .addAnnotation(JvmField::class)
    .visibleAs(element)
    .initializer(initializer)
    .build()

/**
 * `IdsProductId` → `IDS_PRODUCT_ID_CODEC`, `URLValue` → `URL_VALUE_CODEC`, `OrderID` → `ORDER_ID_CODEC`,
 * `EMail` → `E_MAIL_CODEC`.
 * @param role what the property holds, in upper camel case, e.g. `Codec`
 */
internal fun memberPropertyName(element: ValidatedKspGeneratorElement, role: String): String =
    memberClassName(element, role).replace(WORD_BOUNDARY, "_").uppercase()

/**
 * `IdsProductId` → `idsProductIdCodec`, `URLValue` → `urlValueCodec`, `EMail` → `eMailCodec`.
 * @param role what the function hands out, in upper camel case, e.g. `Codec`
 */
internal fun memberFunctionName(element: ValidatedKspGeneratorElement, role: String): String =
    baseName(element) + role

/**
 * The private nested class implementing a member: `Ids.ProductId` → `IdsProductIdCodec`.
 * @param role what the class implements, in upper camel case, e.g. `Codec`
 */
internal fun memberClassName(element: ValidatedKspGeneratorElement, role: String): String =
    element.name.flatName() + role

/**
 * Reports every name the [properties][sharedInstance] of two or more types would share, and returns whether all are
 * unique: a class with duplicate members does not compile. The property and its [nested class][memberClassName] are
 * checked on their own, as each can clash alone: `Isbn_` and `ISBN` share only the property `ISBN_CODEC` with `Isbn`,
 * and `IsbnRedis` with `ReadConverter` shares both names with `Isbn` and `RedisReadConverter`.
 *
 * @param roles the roles of the members, of all classes the generator writes them to; checked together, they would
 * only report a clash across two classes for a role ending in one of the other class
 */
internal fun uniqueMemberNames(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    context: Generator.Context,
    generator: Generator,
): Boolean = reportClashes(elements, roles, ::memberPropertyName, context, generator)

/**
 * Like [uniqueMemberNames], for [functions][memberFunctionName] instead of properties: `ISBN` and `Isbn` share only
 * the function `isbnCodec`.
 */
internal fun uniqueMemberFunctionNames(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    context: Generator.Context,
    generator: Generator,
): Boolean = reportClashes(elements, roles, ::memberFunctionName, context, generator)

private fun reportClashes(
    elements: Iterable<ValidatedKspGeneratorElement>,
    roles: Collection<String>,
    member: (ValidatedKspGeneratorElement, String) -> String,
    context: Generator.Context,
    generator: Generator,
): Boolean {
    // each name to the types whose members would get it, one map per namespace
    val members = sortedMapOf<String, MutableSet<String>>()
    val classes = sortedMapOf<String, MutableSet<String>>()
    for (element in elements) {
        val type = element.name.canonicalName()
        for (role in roles) {
            members.getOrPut(member(element, role)) { sortedSetOf() } += type
            classes.getOrPut(memberClassName(element, role)) { sortedSetOf() } += type
        }
    }
    val reported = mutableSetOf<Set<String>>()
    // members first: a clash is reported by the name users refer to
    listOf(members, classes).forEach { names ->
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
