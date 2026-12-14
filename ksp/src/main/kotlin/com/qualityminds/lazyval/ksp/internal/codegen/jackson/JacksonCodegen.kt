package com.qualityminds.lazyval.ksp.internal.codegen.jackson

import com.qualityminds.lazyval.ksp.internal.codegen.kotlinPoet
import com.qualityminds.lazyval.ksp.internal.codegen.GeneratedStamp.addGeneratedAnnotation
import com.qualityminds.lazyval.ksp.internal.codegen.SharedInstance
import com.qualityminds.lazyval.ksp.internal.codegen.memberClassName
import com.qualityminds.lazyval.ksp.internal.codegen.sharedInstance
import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.naming.Payload
import com.qualityminds.lazyval.naming.Payload.Kind
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName

/**
 * Shared code-generation logic for Jackson serializer/deserializer modules.
 * Parameterized by [GeneratorConfig] to handle Jackson 2 vs 3 differences.
 *
 * ## Null invariants
 *
 * **Serializer:** Jackson never calls `serialize` for a `null` value; null is intercepted
 * upstream at the property-binding level. The generated `serialize(value: DomainType)` method
 * therefore always receives a non-null argument and does not need to guard against null.
 *
 * **Deserializer:** Jackson never calls `deserialize` for a JSON `null` token; null tokens
 * are resolved upstream before the deserializer is invoked. The delegate for a reference payload
 * can still return `null` for another token, which yields a `null` domain-primitive, see
 * [deserializeBody]. The factory method is therefore always called with a non-null raw value.
 *
 * The generated `StdDeserializer` type parameter and `deserialize` return type are nullable
 * where `deserialize` can return `null`:
 * - **Primitive payload, non-nullable factory** → `StdDeserializer<DomainType>`, `deserialize(): DomainType`
 * - **Reference payload, or nullable factory** → `StdDeserializer<DomainType?>`, `deserialize(): DomainType?`
 *
 * Jackson itself does **not** throw when a deserializer returns `null` for a non-null JSON value;
 * the target treats that `null` the way it treats JSON `null`. A Kotlin class read through
 * jackson-module-kotlin fails deserialization for a non-nullable creator parameter, with a
 * `KotlinInvalidNullException`, which is a `MismatchedInputException`. A Java model gets the
 * `null` set silently, whether through a setter or a `@JsonCreator` (`required = true` only asks
 * for the property to be present), so a `NullPointerException` follows at first access unless
 * validation rejects the `null` first. A property is therefore declared `DomainType?` wherever the
 * domain-primitive can be `null`: for a nullable factory, or for input the payload's deserializer
 * reads as `null`.
 */
private val QUARKUS_OBJECT_MAPPER_CUSTOMIZER = ClassName("io.quarkus.jackson", "ObjectMapperCustomizer")
private const val SERIALIZER_ROLE = "Serializer"
private const val DESERIALIZER_ROLE = "Deserializer"

/** The roles of the module's per-type members. */
internal val JACKSON_ROLES = listOf(SERIALIZER_ROLE, DESERIALIZER_ROLE)

/**
 * The (de)serializer with its shared instance, which the module registers. A delegating one has no delegate:
 * Jackson calls `createContextual` on it before the first value, which returns a new instance with one.
 */
private fun member(element: ValidatedKspGeneratorElement, role: String, type: TypeName, implementation: TypeSpec) =
    JacksonCodegen.Member(implementation, sharedInstance(element, role, type, CodeBlock.of("%N()", implementation)))

internal class JacksonCodegen(private val generatorConfig: GeneratorConfig) {

    /** A (de)serializer's private class and its shared instance, handed out by e.g. `isbnSerializer()`. */
    class Member(val implementation: TypeSpec, val shared: SharedInstance)

    fun generateSerializer(element: ValidatedKspGeneratorElement): Member {
        val elementClassName = element.element.toClassName()
        val serializerName = memberClassName(element, SERIALIZER_ROLE)

        val serializeMethod = FunSpec.builder("serialize")
            .addModifiers(KModifier.OVERRIDE)
            .addParameter("value", elementClassName)
            .addParameter("gen", generatorConfig.jsonGenerator())
            .addParameter("ctx", generatorConfig.serializerProvider())
        val builder = TypeSpec.classBuilder(serializerName)
            .addModifiers(KModifier.PRIVATE)
            .superclass(generatorConfig.stdSerializer().parameterizedBy(elementClassName))
            .addSuperclassConstructorParameter(CodeBlock.of("%T::class.java", elementClassName))

        if (element.isPayloadPrimitive) {
            // Exhaustive over Kind on purpose: no else arm, so adding a primitive kind is
            // a compile error here rather than a silent fall-through to writeString.
            val writeStatement = when (element.primitiveKind()) {
                Kind.INT, Kind.LONG, Kind.SHORT, Kind.FLOAT, Kind.DOUBLE ->
                    "gen.writeNumber(${element.kotlin.read("value")})"
                Kind.BOOLEAN -> "gen.writeBoolean(${element.kotlin.read("value")})"
                Kind.CHAR, Kind.BYTE -> "gen.writeString(${element.kotlin.read("value")}.toString())"
            }
            val serializer = builder.addFunction(serializeMethod.addStatement(writeStatement).build()).build()
            return member(element, SERIALIZER_ROLE, generatorConfig.valueSerializer().parameterizedBy(elementClassName), serializer)
        }

        serializeMethod.addStatement("checkNotNull(innerSerializer).serialize(${element.kotlin.read("value")}, gen, ctx)")
        val createContextual = contextualFactory(generatorConfig.valueSerializer(), generatorConfig.serializerProvider())
            .addStatement(
                "return %T(ctx.findContentValueSerializer(%T::class.java, property))",
                ClassName("", serializerName), element.payloadType.toTypeName()
            )
        if (generatorConfig.contextualViaInterface) {
            builder.addSuperinterface(generatorConfig.contextualSerializer())
        }
        val serializer = builder
            .withDelegate("innerSerializer", generatorConfig.valueSerializer())
            .addFunction(createContextual.build())
            .addFunction(serializeMethod.build())
            .build()
        return member(element, SERIALIZER_ROLE, generatorConfig.valueSerializer().parameterizedBy(elementClassName), serializer)
    }

    fun generateDeserializer(element: ValidatedKspGeneratorElement): Member {
        val elementClassName = element.element.toClassName()
        val deserializerName = memberClassName(element, DESERIALIZER_ROLE)
        // A reference payload's delegate can yield null, see deserializeBody
        val returnType = elementClassName.copy(nullable = element.kotlin.createIsNullable || !element.isPayloadPrimitive)

        val deserializeMethod = FunSpec.builder("deserialize")
            .addModifiers(KModifier.OVERRIDE)
            .returns(returnType)
            .addParameter("p", generatorConfig.jsonParser())
            .addParameter("ctx", generatorConfig.deserializationContext())
            .apply(deserializeBody(element))
        val createContextual = contextualFactory(generatorConfig.valueDeserializer(), generatorConfig.deserializationContext())
            .addStatement(
                "return %T(ctx.findContextualValueDeserializer(ctx.constructType(%T::class.java), property))",
                ClassName("", deserializerName), element.payloadType.toTypeName()
            )

        val builder = TypeSpec.classBuilder(deserializerName)
            .addModifiers(KModifier.PRIVATE)
            .superclass(generatorConfig.stdDeserializer().parameterizedBy(returnType))
            .addSuperclassConstructorParameter(CodeBlock.of("%T::class.java", elementClassName))
        if (generatorConfig.contextualViaInterface) {
            builder.addSuperinterface(generatorConfig.contextualDeserializer())
        }
        val deserializer = builder
            .withDelegate("innerDeserializer", generatorConfig.valueDeserializer())
            .addFunction(createContextual.build())
            .addFunction(deserializeMethod.build())
            .build()
        return member(element, DESERIALIZER_ROLE, generatorConfig.valueDeserializer().parameterizedBy(returnType), deserializer)
    }

    /**
     * Reads the payload and rebuilds the domain-primitive from it.
     *
     * Jackson's deserializer for a reference payload can return `null` for a token that is not JSON
     * `null`: a `LocalDate` for `""` by default, a `String` for `[]` under
     * `ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT` or `[null]` under `UNWRAP_SINGLE_VALUE_ARRAYS`, and any
     * deserializer the application registers, e.g. one reading blank input as `null`. The domain-primitive
     * is `null` then, without calling the factory or constructor, as Jackson makes it for JSON `null`.
     * Jackson's deserializer for a primitive payload never returns `null`; it reads `null` as `0` or fails.
     */
    private fun deserializeBody(
        element: ValidatedKspGeneratorElement
    ): FunSpec.Builder.() -> Unit {
        val payloadType = element.payloadType.toTypeName()
        val directRead = directRead(element)
        val delegateRead = "checkNotNull(innerDeserializer).deserialize(p, ctx) as %T"
        return {
            when {
                directRead != null -> {
                    beginControlFlow("val value = if (%L)", directRead.condition)
                    addStatement("%L", directRead.read)
                    nextControlFlow("else")
                    addStatement(delegateRead, payloadType)
                    endControlFlow()
                    addStatement("return %L", element.kotlin.create("value").kotlinPoet())
                }
                element.isPayloadPrimitive -> {
                    addStatement("val value = $delegateRead", payloadType)
                    addStatement("return %L", element.kotlin.create("value").kotlinPoet())
                }
                else -> {
                    addStatement("val value = $delegateRead", payloadType.copy(nullable = true))
                    addStatement("return %L", element.kotlin.createOrNull("value").kotlinPoet())
                }
            }
        }
    }

    /**
     * The delegate as a constructor property, `null` on the instance the module registers and set on
     * every instance [contextualFactory] returns.
     */
    private fun TypeSpec.Builder.withDelegate(name: String, valueType: ClassName): TypeSpec.Builder {
        val delegateType = valueType.parameterizedBy(ANY).copy(nullable = true)
        return primaryConstructor(
            FunSpec.constructorBuilder()
                .addParameter(ParameterSpec.builder(name, delegateType).defaultValue("null").build())
                .build()
        ).addProperty(
            PropertySpec.builder(name, delegateType)
                .addModifiers(KModifier.PRIVATE)
                .initializer(name)
                .build()
        )
    }

    /**
     * `createContextual`, which Jackson calls on the registered instance for every mapper and every
     * property, before the first value is read or written. The (de)serializer it returns carries
     * Jackson's own (de)serializer for the payload type, resolved by that mapper for that property —
     * including whatever the application registered for the payload type, its config overrides, and a
     * `@JsonFormat` on the property. Resolved per call rather than cached on the shared instance, so
     * one mapper's resolution never reaches another.
     */
    private fun contextualFactory(valueType: ClassName, contextType: ClassName): FunSpec.Builder =
        FunSpec.builder("createContextual")
            .addModifiers(KModifier.OVERRIDE)
            .addParameter("ctx", contextType)
            .addParameter("property", generatorConfig.beanProperty().copy(nullable = true))
            .returns(valueType.parameterizedBy(STAR))

    /**
     * A payload read straight off the parser, guarded by the token check Jackson's own deserializer for
     * that payload type makes before its own direct read.
     *
     * @property condition true when the current token can be read as-is
     * @property read the read, valid only where [condition] holds
     */
    private class DirectRead(val condition: CodeBlock, val read: String)

    /**
     * The direct read for a primitive payload, so valid input skips the delegate call. Any other token
     * goes to Jackson's deserializer for the payload type, never to a lenient `valueAs*`: those turn an
     * object, array or boolean into `0` or `1` and leave the parser inside the unconsumed value. Through
     * the delegate, coercion config, `UNWRAP_SINGLE_VALUE_ARRAYS` and `MismatchedInputException`s with the
     * property path are Jackson's.
     *
     * `null` for `Char`: a direct read would need the same one-character-string check Jackson's `char`
     * deserializer starts with, so it would save nothing. `null` for `String` as well, so that a String
     * deserializer the application registers — trimming, sanitizing, rejecting control characters —
     * applies to String payloads too. Every other payload is always delegated.
     */
    private fun directRead(element: ValidatedKspGeneratorElement): DirectRead? {
        if (!element.isPayloadPrimitive) return null
        val jsonToken = generatorConfig.jsonToken()
        val intToken = CodeBlock.of("p.isExpectedNumberIntToken")
        val floatToken = CodeBlock.of("p.hasToken(%T.VALUE_NUMBER_FLOAT)", jsonToken)
        // Exhaustive over Kind on purpose: no else arm, so adding a primitive kind is a compile
        // error here rather than a silent fall-through to the delegate.
        return when (element.primitiveKind()) {
            Kind.INT -> DirectRead(intToken, "p.intValue")
            Kind.LONG -> DirectRead(intToken, "p.longValue")
            Kind.SHORT -> DirectRead(intToken, "p.shortValue")
            Kind.BYTE -> DirectRead(intToken, "p.byteValue")
            Kind.DOUBLE -> DirectRead(floatToken, "p.doubleValue")
            Kind.FLOAT -> DirectRead(floatToken, "p.floatValue")
            Kind.BOOLEAN -> DirectRead(
                CodeBlock.of("p.hasToken(%T.VALUE_TRUE) || p.hasToken(%T.VALUE_FALSE)", jsonToken, jsonToken),
                "p.booleanValue"
            )
            Kind.CHAR -> null
        }
    }

    /**
     * The payload's primitive kind, in a branch already guarded by [isPayloadPrimitive].
     *
     * Kept to one place so the two `when`s over [Kind] stay exhaustive rather than needing an else arm
     * for a case their guard has already ruled out.
     */
    private fun ValidatedKspGeneratorElement.primitiveKind(): Kind =
        (payload as Payload.Primitive).kind

    fun generateModule(
        context: Generator.Context,
        elementTypes: List<ClassName>,
        serializers: List<Member>,
        deserializers: List<Member>,
    ): TypeSpec {
        val companionBuilder = TypeSpec.companionObjectBuilder()
            .addProperties(serializers.map { it.shared.property })
            .addProperties(deserializers.map { it.shared.property })
            .addFunctions(serializers.map { it.shared.accessor })
            .addFunctions(deserializers.map { it.shared.accessor })

        val moduleBuilder = TypeSpec.classBuilder(generatorConfig.lazyvalJacksonModuleName)
            .addKdoc("""
                Jackson module with a serializer and a deserializer per domain-primitive.

                The ones of a single domain-primitive are also available on their own, e.g. `%N()` and
                `%N()`, to be registered with a module of your own.
            """.trimIndent(), serializers.first().shared.accessor, deserializers.first().shared.accessor)
            .superclass(generatorConfig.simpleModule())
            .addSuperclassConstructorParameter("%S, %T.unknownVersion()",
                generatorConfig.lazyvalJacksonModuleName,
                ClassName(generatorConfig.corePackage, "Version"))
            .addGeneratedAnnotation(generatorConfig.executingGenerator, context)
            .addType(companionBuilder.build())
            .addFunction(buildSetupModule(elementTypes, serializers, deserializers))

        serializers.forEach { moduleBuilder.addType(it.implementation) }
        deserializers.forEach { moduleBuilder.addType(it.implementation) }

        return moduleBuilder.build()
    }

    private fun buildSetupModule(
        elementTypes: List<ClassName>,
        serializers: List<Member>,
        deserializers: List<Member>,
    ): FunSpec {
        val builder = FunSpec.builder("setupModule")
            .addModifiers(KModifier.OVERRIDE)
            .addParameter("context", generatorConfig.setupContext())
            .addStatement("super.setupModule(context)")
            .addStatement("val sers = %T()", generatorConfig.simpleSerializers())
            .addStatement("val desers = %T()", generatorConfig.simpleDeserializers())

        for (i in serializers.indices) {
            builder.addStatement("sers.addSerializer(%T::class.java, %N())", elementTypes[i], serializers[i].shared.accessor)
        }
        for (i in deserializers.indices) {
            builder.addStatement("desers.addDeserializer(%T::class.java, %N())", elementTypes[i], deserializers[i].shared.accessor)
        }

        return builder
            .addStatement("context.addSerializers(sers)")
            .addStatement("context.addDeserializers(desers)")
            .build()
    }

    /**
     * The CDI bean registering the module with Quarkus' own mapper, if Quarkus' Jackson integration is on the
     * classpath. A class of its own rather than the module itself, so that the module is the same whether or not
     * registration is enabled.
     */
    fun generateQuarkusCustomizer(module: ClassName, context: Generator.Context): TypeSpec? {
        if (!context.isOnClasspath(QUARKUS_OBJECT_MAPPER_CUSTOMIZER.canonicalName)) {
            return null
        }
        return TypeSpec.classBuilder(module.simpleName + "Customizer")
            .addKdoc("Registers [%T] with the `ObjectMapper` of Quarkus.\n", module)
            .addGeneratedAnnotation(generatorConfig.executingGenerator, context)
            .addAnnotation(AnnotationSpec.builder(ClassName("jakarta.inject", "Singleton")).build())
            .addSuperinterface(QUARKUS_OBJECT_MAPPER_CUSTOMIZER)
            .addFunction(buildQuarkusCustomizer(module))
            .build()
    }

    private fun buildQuarkusCustomizer(module: ClassName): FunSpec =
        FunSpec.builder("customize")
            .addModifiers(KModifier.OVERRIDE)
            .addParameter("objectMapper", generatorConfig.objectMapper())
            .addStatement("objectMapper.registerModule(%T())", module)
            .build()
}
