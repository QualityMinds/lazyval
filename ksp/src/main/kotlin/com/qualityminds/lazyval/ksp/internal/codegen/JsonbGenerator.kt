package com.qualityminds.lazyval.ksp.internal.codegen

import com.qualityminds.lazyval.collections.NonEmptySet
import com.qualityminds.lazyval.ksp.internal.codegen.GeneratedStamp.addGeneratedAnnotation
import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.GeneratorResult
import com.qualityminds.lazyval.ksp.spi.StockGeneratorIds
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName
import java.util.stream.Stream

class JsonbGenerator : Generator {

    companion object {
        private const val OPTION_GENERATED_PACKAGE = "lazyval.jsonb.package"
        private const val OPTION_REGISTER = "lazyval.jsonb.register"

        private val JSONB_ADAPTER = ClassName("jakarta.json.bind.adapter", "JsonbAdapter")
        private val JSONB_CONFIG = ClassName("jakarta.json.bind", "JsonbConfig")
        private val JSONB = ClassName("jakarta.json.bind", "Jsonb")
        private val JSONB_BUILDER = ClassName("jakarta.json.bind", "JsonbBuilder")
        private val CONTEXT_RESOLVER = ClassName("jakarta.ws.rs.ext", "ContextResolver")
        private val PROVIDER_ANNOTATION = ClassName("jakarta.ws.rs.ext", "Provider")
        private val QUARKUS_CUSTOMIZER = ClassName("io.quarkus.jsonb", "JsonbConfigCustomizer")
        private val SINGLETON_ANNOTATION = ClassName("jakarta.inject", "Singleton")

        private const val CONTEXT_RESOLVER_FQCN = "jakarta.ws.rs.ext.ContextResolver"
        private const val QUARKUS_CUSTOMIZER_FQCN = "io.quarkus.jsonb.JsonbConfigCustomizer"
        private const val ADAPTER_ROLE = "Adapter"
    }

    override fun generatorId(): String = StockGeneratorIds.JSONB

    override fun requiredClasspath(): Set<String> = setOf("jakarta.json.bind.adapter.JsonbAdapter")

    override fun supportedOptions(): Set<String> = setOf(OPTION_GENERATED_PACKAGE)

    override fun registrationOption(): String = OPTION_REGISTER

    /** An adapter's private class and its shared instance, handed out by e.g. `isbnAdapter()`. */
    private class AdapterMember(val implementation: TypeSpec, val shared: SharedInstance)

    override fun generate(
        validatedElements: NonEmptySet<ValidatedKspGeneratorElement>,
        context: Generator.Context
    ): Stream<GeneratorResult> {
        if (!uniqueMemberNames(validatedElements, listOf(ADAPTER_ROLE), context, this)) {
            return Stream.empty()
        }
        val adapters = validatedElements.map { generateAdapter(context, it) }
        val providerSpec = generateProvider(adapters)

        val packageName = context.generatorPackage(OPTION_GENERATED_PACKAGE, null)

        val fileSpec = FileSpec.builder(packageName, providerSpec.name!!)
            .addType(providerSpec)
            .build()
        val fileMetadata = GeneratorResult.Metadata(fileSpec.packageName, fileSpec.name)

        val results = Stream.builder<GeneratorResult>()
        results.add(GeneratorResult.Kotlin(fileMetadata, fileSpec.toString()))

        if (context.isRegistrationEnabled()) {
            // On Quarkus the JsonbConfigCustomizer is the idiomatic registration path;
            // a JAX-RS ContextResolver would double-register the same adapters via REST-easy.
            val registrationSpec = when {
                context.isOnClasspath(QUARKUS_CUSTOMIZER_FQCN) -> generateQuarkusCustomizer(context, fileMetadata)
                context.isOnClasspath(CONTEXT_RESOLVER_FQCN) -> generateContextResolver(context, fileMetadata)
                else -> null
            }
            if (registrationSpec != null) {
                val registrationFile = FileSpec.builder(packageName, registrationSpec.name!!)
                    .addType(registrationSpec)
                    .build()
                val registrationMetadata = GeneratorResult.Metadata(registrationFile.packageName, registrationFile.name)
                results.add(GeneratorResult.Kotlin(registrationMetadata, registrationFile.toString()))
            }
        }

        return results.build()
    }

    private fun generateAdapter(context: Generator.Context, element: ValidatedKspGeneratorElement): AdapterMember {
        val elementClassName = element.element.toClassName()
        val adapterName = memberClassName(element, ADAPTER_ROLE)
        // The unwrapped payload: a value class is not a JSON type, whatever it erases to is.
        val payloadTypeName = element.payloadType.toTypeName()
        val objectCreation = element.kotlin.create("value").kotlinPoet()

        val adaptToJson = FunSpec.builder("adaptToJson")
            .addModifiers(KModifier.OVERRIDE)
            .returns(payloadTypeName)
            .addParameter("obj", elementClassName)
            .addStatement("return ${element.kotlin.read("obj")}")
            .build()

        val adaptFromJson = FunSpec.builder("adaptFromJson")
            .addModifiers(KModifier.OVERRIDE)
            .returns(elementClassName.copy(nullable = true))
            .addParameter("value", payloadTypeName)
            .addStatement("return %L", objectCreation)
            .build()

        val adapterType = JSONB_ADAPTER.parameterizedBy(elementClassName, payloadTypeName)
        val adapter = TypeSpec.classBuilder(adapterName)
            .addGeneratedAnnotation(JsonbGenerator::class, context)
            .addModifiers(KModifier.PRIVATE)
            .addSuperinterface(adapterType)
            .addFunction(adaptToJson)
            .addFunction(adaptFromJson)
            .build()
        return AdapterMember(adapter, sharedInstance(element, ADAPTER_ROLE, adapterType, CodeBlock.of("%N()", adapter)))
    }

    private fun generateContextResolver(context: Generator.Context, adaptersMetadata: GeneratorResult.Metadata): TypeSpec {
        val adaptersType = ClassName(adaptersMetadata.packageName, adaptersMetadata.className)

        // Jsonb instances are expensive to create and thread-safe per the JSON-B spec, so the
        // resolver caches a single instance instead of rebuilding it on every JAX-RS lookup.
        val jsonbProperty = PropertySpec.builder("jsonb", JSONB)
            .addModifiers(KModifier.PRIVATE)
            .initializer("%T.create(%T.config())", JSONB_BUILDER, adaptersType)
            .build()

        val getContextFun = FunSpec.builder("getContext")
            .addModifiers(KModifier.OVERRIDE)
            .returns(JSONB)
            .addParameter("type", Class::class.asClassName().parameterizedBy(STAR))
            .addStatement("return jsonb")
            .build()

        return TypeSpec.classBuilder("LazyvalJsonbContextResolver")
            .addGeneratedAnnotation(JsonbGenerator::class, context)
            .addAnnotation(PROVIDER_ANNOTATION)
            .addSuperinterface(CONTEXT_RESOLVER.parameterizedBy(JSONB))
            .addProperty(jsonbProperty)
            .addFunction(getContextFun)
            .build()
    }

    private fun generateProvider(adapters: List<AdapterMember>): TypeSpec {
        val adapterArrayType = ARRAY.parameterizedBy(JSONB_ADAPTER.parameterizedBy(STAR, STAR))

        val adaptersBody = CodeBlock.builder()
            .add("return arrayOf(\n")
            .indent()
        for (i in adapters.indices) {
            adaptersBody.add("%N()", adapters[i].shared.accessor)
            if (i < adapters.size - 1) {
                adaptersBody.add(",")
            }
            adaptersBody.add("\n")
        }
        adaptersBody.unindent().add(")")

        val adaptersFun = FunSpec.builder("adapters")
            .addAnnotation(JvmStatic::class)
            .returns(adapterArrayType)
            .addCode(adaptersBody.build())
            .build()

        val configFun = FunSpec.builder("config")
            .addAnnotation(JvmStatic::class)
            .returns(JSONB_CONFIG)
            .addStatement("return %T().withAdapters(*adapters())", JSONB_CONFIG)
            .build()

        val companionBuilder = TypeSpec.companionObjectBuilder()
            .addProperties(adapters.map { it.shared.property })
            .addFunction(adaptersFun)
            .addFunction(configFun)
            .addFunctions(adapters.map { it.shared.accessor })
            .build()

        val providerBuilder = TypeSpec.classBuilder("LazyvalJsonbAdapters")
            .addKdoc(
                "JSON-B adapters for the domain-primitives: all of them via [adapters] or [config], or the one of\n" +
                    "a single domain-primitive, e.g. `%N()`.\n",
                adapters.first().shared.accessor
            )
            .addType(companionBuilder)

        adapters.forEach { providerBuilder.addType(it.implementation) }

        return providerBuilder.build()
    }

    /**
     * The CDI bean applying the adapters to the `JsonbConfig` of Quarkus. A class of its own rather than
     * `LazyvalJsonbAdapters` itself, so that the adapters class is the same whether or not registration is
     * enabled.
     */
    private fun generateQuarkusCustomizer(context: Generator.Context, adaptersMetadata: GeneratorResult.Metadata): TypeSpec {
        val adaptersType = ClassName(adaptersMetadata.packageName, adaptersMetadata.className)

        val customizeFun = FunSpec.builder("customize")
            .addModifiers(KModifier.OVERRIDE)
            .addParameter("jsonbConfig", JSONB_CONFIG)
            .addStatement("jsonbConfig.withAdapters(*%T.adapters())", adaptersType)
            .build()

        return TypeSpec.classBuilder("LazyvalJsonbConfigCustomizer")
            .addKdoc("Applies [%T.adapters] to the `JsonbConfig` of Quarkus.\n", adaptersType)
            .addGeneratedAnnotation(JsonbGenerator::class, context)
            .addAnnotation(SINGLETON_ANNOTATION)
            .addSuperinterface(QUARKUS_CUSTOMIZER)
            .addFunction(customizeFun)
            .build()
    }
}
