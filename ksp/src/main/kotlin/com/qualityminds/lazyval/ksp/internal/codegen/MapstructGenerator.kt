package com.qualityminds.lazyval.ksp.internal.codegen

import com.qualityminds.lazyval.collections.NonEmptySet
import com.qualityminds.lazyval.ksp.internal.codegen.GeneratedStamp.addGeneratedAnnotation
import com.qualityminds.lazyval.ksp.spi.*
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.ksp.toTypeName
import java.util.stream.Stream

/**
 * Generates `LazyvalMapper`, an interface whose companion object holds two `@JvmStatic` functions per
 * domain-primitive.
 *
 * MapStruct runs in javac and only sees the compiled class. `@JvmStatic` puts the functions on the interface
 * itself as static methods, which MapStruct calls without an instance. As plain interface functions they would
 * need an implementation, and MapStruct generates none without `@Mapper`.
 */
class MapstructGenerator : Generator {

    companion object {
        private const val OPTION_GENERATED_PACKAGE = "lazyval.mapstruct.package"
        private const val MAPPER = "LazyvalMapper"
    }

    override fun generatorId(): String = StockGeneratorIds.MAPSTRUCT

    override fun requiredClasspath(): Set<String> = setOf("org.mapstruct.Mapper")

    override fun supportedOptions(): Set<String> {
        return setOf(OPTION_GENERATED_PACKAGE)
    }

    override fun generate(
        validatedElements: NonEmptySet<ValidatedKspGeneratorElement>,
        context: Generator.Context
    ): Stream<GeneratorResult> {
        val companion = TypeSpec.companionObjectBuilder()
        val mapper = TypeSpec.interfaceBuilder(MAPPER)
            .addGeneratedAnnotation(MapstructGenerator::class, context)

        validatedElements.forEach { element ->
            companion.addFunction(mapToPayload(element))
            companion.addFunction(mapFromPayload(element))
            // The interface rather than the single function: Kotlin allows @JvmStatic only on public members of
            // an interface's companion. Java, and so MapStruct, sees an internal interface as public.
            mapper.visibleAs(element)
        }

        val packageName = context.generatorPackage(OPTION_GENERATED_PACKAGE, null)
        val file = FileSpec.builder(packageName, MAPPER)
            .addType(mapper.addType(companion.build()).build())
            .build()

        return Stream.of(GeneratorResult.Kotlin(
            GeneratorResult.Metadata(packageName, MAPPER),
            file.toString()))
    }

    // Both functions trade in payloadType rather than the declared payload: a value class in a signature would
    // mangle the function's JVM name, which Java can't call. flatName on the domain half, so two nested types
    // of the same simple name cannot collide into one signature. Null maps to null, except where the payload is
    // a primitive and cannot carry it.

    private fun mapToPayload(element: ValidatedKspGeneratorElement): FunSpec {
        val nullable = !element.isPayloadPrimitive
        val read = if (nullable) element.kotlin.readOrNull("type") else element.kotlin.read("type")

        return FunSpec.builder("map${element.name.flatName()}To${element.payload.identifier()}")
            .addAnnotation(JvmStatic::class)
            .addParameter("type", element.name.toKotlinPoet().copy(nullable = nullable))
            .returns(element.payloadType.toTypeName().copy(nullable = nullable))
            .addStatement("return %L", read.kotlinPoet())
            .build()
    }

    private fun mapFromPayload(element: ValidatedKspGeneratorElement): FunSpec {
        val nullable = !element.isPayloadPrimitive
        val creation = if (nullable) element.kotlin.createOrNull("value") else element.kotlin.create("value")

        return FunSpec.builder("map${element.payload.identifier()}To${element.name.flatName()}")
            .addAnnotation(JvmStatic::class)
            .addParameter("value", element.payloadType.toTypeName().copy(nullable = nullable))
            // a factory such as ofNullable can answer null for a primitive as well
            .returns(element.name.toKotlinPoet().copy(nullable = nullable || element.kotlin.createIsNullable))
            .addStatement("return %L", creation.kotlinPoet())
            .build()
    }
}
