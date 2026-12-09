package com.qualityminds.lazyval.ksp.internal.codegen.jackson

import com.qualityminds.lazyval.ksp.spi.Generator
import com.squareup.kotlinpoet.ClassName
import kotlin.reflect.KClass

/**
 * Captures the package/class differences between Jackson 2 and Jackson 3.
 *
 * [contextualViaInterface]: Jackson 2 calls `createContextual` only on a (de)serializer that implements
 * [contextualSerializer] or [contextualDeserializer]; Jackson 3 declares it on every one.
 *
 * [quarkus]: how the module registers with Quarkus' own mapper. Each Quarkus major integrates exactly one
 * Jackson major, so the registration belongs to the Jackson version, see [QuarkusRegistration].
 */
@Suppress("TooManyFunctions") // Centralizes Jackson 2/3 type projections; splitting would scatter version-difference data.
internal enum class GeneratorConfig(
    val spiPackage: String,
    val spiClass: String,
    val corePackage: String,
    val databindPackage: String,
    val serStdPackage: String,
    val deserStdPackage: String,
    val modulePackage: String,
    val serializerProviderClass: String,
    val deserializationContextClass: String,
    val setupContextOuterClass: String,
    val quarkus: QuarkusRegistration,
    val lazyvalJacksonModuleName: String,
    val valueSerializerClass: String,
    val valueDeserializerClass: String,
    val contextualViaInterface: Boolean,
    val executingGenerator: KClass<out Generator>
) {
    JACKSON_2(
        spiPackage = "com.fasterxml.jackson.databind",
        spiClass = "Module",
        corePackage = "com.fasterxml.jackson.core",
        databindPackage = "com.fasterxml.jackson.databind",
        serStdPackage = "com.fasterxml.jackson.databind.ser.std",
        deserStdPackage = "com.fasterxml.jackson.databind.deser.std",
        modulePackage = "com.fasterxml.jackson.databind.module",
        serializerProviderClass = "SerializerProvider",
        deserializationContextClass = "DeserializationContext",
        setupContextOuterClass = "Module",
        quarkus = QuarkusRegistration(
            customizer = ClassName("io.quarkus.jackson", "ObjectMapperCustomizer"),
            customized = ClassName("com.fasterxml.jackson.databind", "ObjectMapper"),
            parameterName = "objectMapper",
            registerMethod = "registerModule"
        ),
        lazyvalJacksonModuleName = "LazyvalJackson2Module",
        valueSerializerClass = "JsonSerializer",
        valueDeserializerClass = "JsonDeserializer",
        contextualViaInterface = true,
        executingGenerator = Jackson2Generator::class
    ),
    JACKSON_3(
        spiPackage = "tools.jackson.databind",
        spiClass = "JacksonModule",
        corePackage = "tools.jackson.core",
        databindPackage = "tools.jackson.databind",
        serStdPackage = "tools.jackson.databind.ser.std",
        deserStdPackage = "tools.jackson.databind.deser.std",
        modulePackage = "tools.jackson.databind.module",
        serializerProviderClass = "SerializationContext",
        deserializationContextClass = "DeserializationContext",
        setupContextOuterClass = "JacksonModule",
        quarkus = QuarkusRegistration(
            customizer = ClassName("io.quarkus.jackson", "JsonMapperBuilderCustomizer"),
            customized = ClassName("tools.jackson.databind.json", "JsonMapper", "Builder"),
            parameterName = "builder",
            registerMethod = "addModule"
        ),
        lazyvalJacksonModuleName = "LazyvalJacksonModule",
        valueSerializerClass = "ValueSerializer",
        valueDeserializerClass = "ValueDeserializer",
        contextualViaInterface = false,
        executingGenerator = Jackson3Generator::class
    );

    fun jsonGenerator(): ClassName = ClassName(corePackage, "JsonGenerator")
    fun jsonParser(): ClassName = ClassName(corePackage, "JsonParser")
    fun jsonToken(): ClassName = ClassName(corePackage, "JsonToken")
    fun stdSerializer(): ClassName = ClassName(serStdPackage, "StdSerializer")
    fun stdDeserializer(): ClassName = ClassName(deserStdPackage, "StdDeserializer")
    fun serializerProvider(): ClassName = ClassName(databindPackage, serializerProviderClass)
    fun deserializationContext(): ClassName = ClassName(databindPackage, deserializationContextClass)
    fun simpleModule(): ClassName = ClassName(modulePackage, "SimpleModule")
    fun simpleSerializers(): ClassName = ClassName(modulePackage, "SimpleSerializers")
    fun simpleDeserializers(): ClassName = ClassName(modulePackage, "SimpleDeserializers")
    fun setupContext(): ClassName = ClassName(databindPackage, setupContextOuterClass, "SetupContext")
    fun valueSerializer(): ClassName = ClassName(databindPackage, valueSerializerClass)
    fun valueDeserializer(): ClassName = ClassName(databindPackage, valueDeserializerClass)
    fun beanProperty(): ClassName = ClassName(databindPackage, "BeanProperty")
    fun contextualSerializer(): ClassName = ClassName("$databindPackage.ser", "ContextualSerializer")
    fun contextualDeserializer(): ClassName = ClassName("$databindPackage.deser", "ContextualDeserializer")
}

/**
 * The Quarkus customizer the module implements to register itself, and what it is handed.
 * Quarkus 3 integrates Jackson 2 through `ObjectMapperCustomizer.customize(ObjectMapper)`; Quarkus 4 replaced
 * it for Jackson 3 with `JsonMapperBuilderCustomizer.customize(JsonMapper.Builder)`. A Jackson version whose
 * customizer is missing (Jackson 3 on Quarkus 3, Jackson 2 on Quarkus 4) has no Quarkus mapper to register
 * with, so the module is generated without it.
 *
 * @property customizer the customizer interface, its presence on the classpath is the Quarkus detection
 * @property customized the single parameter of `customize`
 * @property parameterName the name of that parameter
 * @property registerMethod the method on [customized] that takes the module
 */
internal data class QuarkusRegistration(
    val customizer: ClassName,
    val customized: ClassName,
    val parameterName: String,
    val registerMethod: String
)
