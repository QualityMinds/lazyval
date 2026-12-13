package com.qualityminds.lazyval.ksp.internal.codegen.jackson

import com.qualityminds.lazyval.collections.NonEmptySet
import com.qualityminds.lazyval.ksp.spi.Generator
import com.qualityminds.lazyval.ksp.spi.GeneratorResult
import com.qualityminds.lazyval.ksp.spi.StockGeneratorIds
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.ksp.toClassName
import java.util.stream.Stream

class Jackson2Generator : Generator {

    companion object {
        private const val OPTION_GENERATED_PACKAGE = "lazyval.jackson.package"
        private const val OPTION_REGISTER = "lazyval.jackson.register"
        private val VERSION = GeneratorConfig.JACKSON_2
    }

    private val codegen = JacksonCodegen(VERSION)

    override fun generatorId(): String = StockGeneratorIds.JACKSON_2

    override fun requiredClasspath(): Set<String> = setOf("com.fasterxml.jackson.databind.Module")

    override fun supportedOptions(): Set<String> = setOf(OPTION_GENERATED_PACKAGE)

    override fun registrationOption(): String = OPTION_REGISTER

    @Suppress("DuplicatedCode")
    override fun generate(
        validatedElements: NonEmptySet<ValidatedKspGeneratorElement>,
        context: Generator.Context
    ): Stream<GeneratorResult> {
        val serializers = mutableListOf<TypeSpec>()
        val deserializers = mutableListOf<TypeSpec>()
        val elementTypes = mutableListOf<ClassName>()
        validatedElements.forEach { element ->
            serializers += codegen.generateSerializer(element)
            deserializers += codegen.generateDeserializer(element)
            elementTypes += element.element.toClassName()
        }

        val typeSpec = codegen.generateModule(context, serializers, deserializers, elementTypes)

        val jacksonModulePackage = context.generatorPackage(OPTION_GENERATED_PACKAGE, null)

        val fileSpec = FileSpec.builder(jacksonModulePackage, typeSpec.name!!)
            .addType(typeSpec)
            .build()

        val fileMetadata = GeneratorResult.Metadata(fileSpec.packageName, fileSpec.name)

        val results = mutableListOf<GeneratorResult>(GeneratorResult.Kotlin(fileMetadata, fileSpec.toString()))
        if (context.isRegistrationEnabled()) {
            results += GeneratorResult.ServiceLoader(
                GeneratorResult.Metadata(VERSION.spiPackage, VERSION.spiClass),
                fileMetadata
            )
            codegen.generateQuarkusCustomizer(ClassName(jacksonModulePackage, typeSpec.name!!), context)
                ?.let { FileSpec.builder(jacksonModulePackage, it.name!!).addType(it).build() }
                ?.let { results += GeneratorResult.Kotlin(GeneratorResult.Metadata(it.packageName, it.name), it.toString()) }
        }
        return results.stream()
    }
}
