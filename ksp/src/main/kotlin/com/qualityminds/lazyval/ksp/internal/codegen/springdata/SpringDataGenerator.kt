package com.qualityminds.lazyval.ksp.internal.codegen.springdata

import com.qualityminds.lazyval.collections.NonEmptySet
import com.qualityminds.lazyval.ksp.internal.codegen.GeneratedStamp.addGeneratedAnnotation
import com.qualityminds.lazyval.ksp.internal.codegen.kotlinPoet
import com.qualityminds.lazyval.ksp.internal.codegen.SharedInstance
import com.qualityminds.lazyval.ksp.internal.codegen.memberClassName
import com.qualityminds.lazyval.ksp.internal.codegen.sharedInstance
import com.qualityminds.lazyval.ksp.internal.codegen.uniqueMemberNames
import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.GeneratorResult
import com.qualityminds.lazyval.ksp.spi.StockGeneratorIds
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName
import java.util.stream.Stream

/**
 * Generates Spring Data `Converter` read/write pairs for each domain-primitive and bundles them into
 * `LazyvalSpringDataConverters`, with one function per store returning its converters. The
 * `LazyvalSpringDataConfiguration` file registers them with the store's `CustomConversions` bean; it is
 * left out when registration is disabled (`lazyval.springdata.register`).
 *
 * ## Null invariants
 *
 * Spring Data's `Converter` contract guarantees a **non-null** `source` argument for both read
 * and write converters; null column values are resolved by Spring Data before the converter is
 * invoked and never reach `convert`.
 *
 * ### Read converters
 *
 * The `Converter` type parameter and `convert` return type reflect the factory method's
 * declared nullability:
 * - **Non-nullable factory** → `Converter<InnerType, DomainType>`, returns `DomainType`
 * - **Nullable factory** → `Converter<InnerType, DomainType?>`, returns `DomainType?`
 *
 * When a nullable factory returns `null` for a non-null DB value (e.g. a blank-string guard),
 * Spring Data propagates `null` to the target property. The target property **must** be
 * declared as a nullable Kotlin property (`val x: DomainType?`); otherwise a
 * `NullPointerException` will be thrown at first access.
 *
 * ### Write converters
 *
 * The payload inside a domain-primitive is always non-nullable (lazyval rejects nullable
 * payloads at compile time). Write converters therefore always return a non-null
 * value: `Converter<DomainType, InnerType>`.
 */
// File-level rather than in a companion so the emission functions at the bottom of the file can see
// them too — a companion's private members are visible to the class only.
private const val OPTION_GENERATED_PACKAGE = "lazyval.springdata.package"
private const val OPTION_REGISTER = "lazyval.springdata.register"
private const val CONFIGURATION_NAME = "LazyvalSpringDataConfiguration"
private const val CONVERTERS_NAME = "LazyvalSpringDataConverters"
private const val READ_ROLE = "ReadConverter"
private const val WRITE_ROLE = "WriteConverter"
// the "Redis" infix keeps them apart from the payload converters other stores share
private const val REDIS_READ_ROLE = "RedisReadConverter"
private const val REDIS_WRITE_ROLE = "RedisWriteConverter"

/** The roles of the per-type members each converter kind brings, in all classes. */
private val ROLES = mapOf(
    SpringDataStore.ConverterKind.PAYLOAD to listOf(READ_ROLE, WRITE_ROLE),
    SpringDataStore.ConverterKind.BINARY to listOf(REDIS_READ_ROLE, REDIS_WRITE_ROLE) + REDIS_API_ROLES,
)

private const val CONVERTER_FQN = "org.springframework.core.convert.converter.Converter"
private const val READING_CONVERTER_FQN = "org.springframework.data.convert.ReadingConverter"
private const val WRITING_CONVERTER_FQN = "org.springframework.data.convert.WritingConverter"

private val READING_CONVERTER = ClassName("org.springframework.data.convert", "ReadingConverter")
private val WRITING_CONVERTER = ClassName("org.springframework.data.convert", "WritingConverter")
private val CONVERTER = ClassName("org.springframework.core.convert.converter", "Converter")
private val CONFIGURATION = ClassName("org.springframework.context.annotation", "Configuration")
private val BEAN = ClassName("org.springframework.context.annotation", "Bean")
private val CONDITIONAL_ON_MISSING_BEAN = ClassName(
    "org.springframework.boot.autoconfigure.condition", "ConditionalOnMissingBean"
)

class SpringDataGenerator : Generator {

    override fun generatorId(): String = StockGeneratorIds.SPRING_DATA

    override fun requiredClasspath(): Set<String> =
        setOf(
            "org.springframework.data.convert.ReadingConverter",
            "org.springframework.data.convert.WritingConverter")

    override fun supportedOptions(): Set<String> =
        setOf(OPTION_GENERATED_PACKAGE) + SpringDataStore.entries.map { it.optionKey }

    override fun registrationOption(): String = OPTION_REGISTER

    override fun supersedes(): Set<String> =
        setOf(StockGeneratorIds.CASSANDRA_CODEC, StockGeneratorIds.MONGODB_CODEC, StockGeneratorIds.REDIS_LETTUCE_CODEC)

    override fun generate(
        validatedElements: NonEmptySet<ValidatedKspGeneratorElement>,
        context: Generator.Context
    ): Stream<GeneratorResult> {
        val (activeStores, inactiveStores) = SpringDataStore.entries
            .partition { context.isOnClasspath(it.conversionsFqn) }
        if (activeStores.isEmpty()) {
            return Stream.empty()
        }

        val converterPackage = context.generatorPackage(OPTION_GENERATED_PACKAGE, "boundary.persistence")

        inactiveStores.forEach { warnIfOptionSetForMissingStore(it, context) }
        // LinkedHashMap, so bean methods are emitted in SpringDataStore declaration order
        val userConverters = activeStores.associateWith { validateUserConverters(it, context, converterPackage) }

        val converters = ClassName(converterPackage, CONVERTERS_NAME)
        val redis = activeStores.any { it.converterKind == SpringDataStore.ConverterKind.BINARY }
        // only the kinds an active store needs: a Redis-only build carries no payload converters.
        // Sorted, so payload converters come before the Redis ones whatever the store order.
        val kinds = activeStores.map { it.converterKind }.distinct().sorted()
        if (!uniqueMemberNames(validatedElements, kinds.flatMap { ROLES.getValue(it) }, context, this)) {
            return Stream.empty()
        }

        val converterSpecs = kinds.associateWith { buildConverters(it, validatedElements, converters) }

        val convertersSpec = buildSpringDataConverters(converterSpecs, userConverters, context, redis, validatedElements, converters)
        val convertersFile = FileSpec.builder(converterPackage, CONVERTERS_NAME)
            .addType(convertersSpec)
            .apply { if (redis) addProperty(buildRedisPayload()) }
            .apply { converterSpecs.values.flatten().forEach { addType(it.implementation) } }
            .build()

        val results = mutableListOf<GeneratorResult>(
            GeneratorResult.Kotlin(
                GeneratorResult.Metadata(convertersFile.packageName, convertersFile.name),
                convertersFile.toString()
            )
        )
        if (context.isRegistrationEnabled()) {
            val configurationFile = FileSpec.builder(converterPackage, CONFIGURATION_NAME)
                .addType(buildSpringDataConfiguration(activeStores, context, redis, converterPackage, converters))
                .build()
            results += GeneratorResult.Kotlin(
                GeneratorResult.Metadata(configurationFile.packageName, configurationFile.name),
                configurationFile.toString()
            )
        }
        return results.stream()
    }

    private fun validateUserConverters(
        store: SpringDataStore,
        context: Generator.Context,
        converterPackage: String
    ): List<String> {
        val optionKey = store.optionKey
        val raw = context.getSetting(optionKey) ?: return emptyList()
        if (raw.isBlank()) return emptyList()

        val fqns = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val valid = mutableListOf<String>()
        for (fqn in fqns) {
            val info = context.inspectClass(fqn)
            if (info == null) {
                context.logError(this, "$optionKey: class '$fqn' not found on compile classpath")
                continue
            }
            var ok = true
            if (!info.isAssignableTo(CONVERTER_FQN)) {
                context.logError(this, "$optionKey: class '$fqn' does not implement $CONVERTER_FQN")
                ok = false
            }
            if (!info.isAccessibleFrom(converterPackage)) {
                context.logError(this, "$optionKey: class '$fqn' is not accessible from the generated converters at package '$converterPackage'")
                ok = false
            }
            if (!info.hasAccessibleNoArgConstructor(converterPackage)) {
                context.logError(this, "$optionKey: class '$fqn' must declare a no-arg constructor accessible from the generated converters at package '$converterPackage'")
                ok = false
            }
            if (!info.hasAnnotation(READING_CONVERTER_FQN) && !info.hasAnnotation(WRITING_CONVERTER_FQN)) {
                context.logError(this, "$optionKey: class '$fqn' must be annotated with @ReadingConverter or @WritingConverter")
                ok = false
            }
            if (ok) {
                valid += fqn
            }
        }
        return valid
    }

    private fun warnIfOptionSetForMissingStore(store: SpringDataStore, context: Generator.Context) {
        val raw = context.getSetting(store.optionKey)
        if (!raw.isNullOrBlank()) {
            context.logWarning(
                this,
                "${store.optionKey} is set but ${store.label} Spring Data is not on the classpath; the option will be ignored"
            )
        }
    }
}

// ── emission ────────────────────────────────────────────────────────────────────────────────────
// Top-level rather than members: these need no generator state, and keeping them out of the class
// keeps SpringDataGenerator focused on deciding *what* to generate.

private fun buildConverters(
    kind: SpringDataStore.ConverterKind,
    elements: NonEmptySet<ValidatedKspGeneratorElement>,
    converters: ClassName,
): List<ConverterMember> = elements.flatMap { element ->
    when (kind) {
        SpringDataStore.ConverterKind.PAYLOAD -> listOf(
            converterMember(element, READ_ROLE, ::buildReadConverter),
            converterMember(element, WRITE_ROLE, ::buildWriteConverter),
        )
        SpringDataStore.ConverterKind.BINARY -> {
            val serializers = redisSerializersOf(converters)
            listOf(
                converterMember(element, REDIS_READ_ROLE) { e, name -> buildRedisReadConverter(e, name, serializers) },
                converterMember(element, REDIS_WRITE_ROLE) { e, name -> buildRedisWriteConverter(e, name, serializers) },
            )
        }
    }
}

/**
 * A converter's private class, e.g. `IsbnReadConverter`, and its shared instance, handed out by e.g.
 * `isbnReadConverter()`.
 */
private class ConverterMember(val implementation: TypeSpec, val shared: SharedInstance)

/**
 * @param role  what the converter does, e.g. `ReadConverter`; names class, property and function
 * @param build builds the class from the element and the class name
 */
private fun converterMember(
    element: ValidatedKspGeneratorElement,
    role: String,
    build: (ValidatedKspGeneratorElement, String) -> TypeSpec,
): ConverterMember {
    val implementation = build(element, memberClassName(element, role))
    val type = implementation.superinterfaces.keys.first()
    return ConverterMember(implementation, sharedInstance(element, role, type, CodeBlock.of("%N()", implementation)))
}

private fun buildReadConverter(element: ValidatedKspGeneratorElement, className: String): TypeSpec {
    val elementClassName = element.element.toClassName()
    val payloadTypeName = element.payloadType.toTypeName()
    val returnType = elementClassName.copy(nullable = element.kotlin.createIsNullable)

    return TypeSpec.classBuilder(className)
        .addModifiers(KModifier.PRIVATE)
        .addAnnotation(READING_CONVERTER)
        .addSuperinterface(
            CONVERTER.parameterizedBy(payloadTypeName.copy(nullable = false), returnType)
        )
        .addFunction(
            FunSpec.builder("convert")
                .addModifiers(KModifier.OVERRIDE)
                .addParameter("source", payloadTypeName.copy(nullable = false))
                .returns(returnType)
                .addStatement("return %L", element.kotlin.create("source").kotlinPoet())
                .build()
        )
        .build()
}

private fun buildWriteConverter(element: ValidatedKspGeneratorElement, className: String): TypeSpec {
    val elementClassName = element.element.toClassName()
    val payloadTypeName = element.payloadType.toTypeName()

    return TypeSpec.classBuilder(className)
        .addModifiers(KModifier.PRIVATE)
        .addAnnotation(WRITING_CONVERTER)
        .addSuperinterface(
            CONVERTER.parameterizedBy(elementClassName, payloadTypeName.copy(nullable = false))
        )
        .addFunction(
            FunSpec.builder("convert")
                .addModifiers(KModifier.OVERRIDE)
                .addParameter("source", elementClassName)
                .returns(payloadTypeName.copy(nullable = false))
                .addStatement("return ${element.kotlin.read("source")}")
                .build()
        )
        .build()
}

/**
 * The converters per store, which users can hand to a `CustomConversions` of their own. Generated whether or
 * not registration is enabled.
 */
@Suppress("LongParameterList")
private fun buildSpringDataConverters(
    converterSpecs: Map<SpringDataStore.ConverterKind, List<ConverterMember>>,
    userConverters: Map<SpringDataStore, List<String>>,
    context: Generator.Context,
    redis: Boolean,
    elements: NonEmptySet<ValidatedKspGeneratorElement>,
    converters: ClassName,
): TypeSpec {
    val convertersBuilder = TypeSpec.objectBuilder(converters)
        .addGeneratedAnnotation(SpringDataGenerator::class, context)
        .addKdoc("""
            Generated Spring Data converters, per store and per domain-primitive.

            `$CONFIGURATION_NAME` registers them with each store's `CustomConversions` bean. With registration
            disabled, hand them to a `CustomConversions` bean of your own: all of a store's converters
            at once, or the ones of single domain-primitives.

            Generated by the Lazyval annotation processor. Do not modify.
        """.trimIndent())

    userConverters.forEach { (store, userFqns) ->
        convertersBuilder.addFunction(
            buildConvertersFunction(store, converterSpecs.getValue(store.converterKind), userFqns)
        )
    }
    // payload converters before the Redis ones, as the map is sorted by kind
    converterSpecs.values.flatten().forEach { convertersBuilder.addProperty(it.shared.property).addFunction(it.shared.accessor) }

    if (redis) {
        convertersBuilder.addType(buildRedisSerializers(elements))
        convertersBuilder.addType(buildRedisCacheKeys(elements, redisSerializersOf(converters)))
    }

    return convertersBuilder.build()
}

/**
 * The registration: a `CustomConversions` bean per store, built from `LazyvalSpringDataConverters`.
 */
private fun buildSpringDataConfiguration(
    activeStores: List<SpringDataStore>,
    context: Generator.Context,
    redis: Boolean,
    converterPackage: String,
    converters: ClassName,
): TypeSpec {
    val hasConditionalOnMissingBean = context.isOnClasspath(
        "org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean"
    )

    val configBuilder = TypeSpec.classBuilder(ClassName(converterPackage, CONFIGURATION_NAME))
        .addGeneratedAnnotation(SpringDataGenerator::class, context)
        .addAnnotation(CONFIGURATION)
        .addKdoc("""
            Generated Spring Data converter configuration.

            Registers the read/write converters of [%T] with the appropriate Spring Data
            store-specific conversion service.

            Generated by the Lazyval annotation processor. Do not modify.
        """.trimIndent(), converters)

    activeStores.forEach { store ->
        configBuilder.addFunction(buildBeanMethod(store, converters, hasConditionalOnMissingBean))
    }

    if (redis) {
        configBuilder.addType(buildRedisCompanion())
    }

    return configBuilder.build()
}

private fun buildBeanMethod(
    store: SpringDataStore,
    converters: ClassName,
    hasConditionalOnMissingBean: Boolean
): FunSpec {
    val builder = FunSpec.builder(store.beanName)
        .addAnnotation(BEAN)
        .returns(store.conversionsType)
    if (hasConditionalOnMissingBean) {
        builder.addAnnotation(CONDITIONAL_ON_MISSING_BEAN)
    }
    store.construction.parameters().forEach { builder.addParameter(it) }
    store.construction.addReturnStatement(builder, store.conversionsType,
        CodeBlock.of("%T.%N()", converters, store.convertersMethod))
    return builder.build()
}

private fun buildConvertersFunction(
    store: SpringDataStore,
    generated: List<ConverterMember>,
    userFqns: List<String>
): FunSpec {
    val conversions = store.conversionsType.simpleName
    val convertersCall = "$CONVERTERS_NAME.${store.convertersMethod}()"
    val builder = FunSpec.builder(store.convertersMethod)
        .addKdoc("The converters for `%L`, e.g. `%L`.\n", conversions, store.construction.example(conversions, convertersCall))
    if (userFqns.isNotEmpty()) {
        builder.addKdoc(
            "\nStarts with the ones configured via `%L`, which take precedence over the generated ones.\n",
            store.optionKey
        )
    }
    return builder
        .addAnnotation(JvmStatic::class)
        .returns(LIST.parameterizedBy(CONVERTER.parameterizedBy(STAR, STAR)))
        .addStatement(
            "return listOf(\n%L\n)",
            buildConverterListInit(generated, userFqns, store.optionKey)
        )
        .build()
}

// CustomConversions registers the first converter for a type pair last, so it wins: the user's come first
private fun buildConverterListInit(
    generated: List<ConverterMember>,
    userFqns: List<String>,
    userOptionKey: String
): String {
    val userComment = if (userFqns.isEmpty()) "" else "    // user-supplied via $userOptionKey:\n"
    val entries = userFqns.map { "    $it()" } + generated.map { "    ${it.shared.accessor.name}()" }
    return userComment + entries.joinToString(",\n")
}
