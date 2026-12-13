package com.qualityminds.lazyval.processor.internal.codegen;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeMirror;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

/**
 * Generates a JPA {@code AttributeConverter} for each domain-primitive.
 *
 * <h1>Null invariants</h1>
 * Both {@code convertToDatabaseColumn} and {@code convertToEntityAttribute} guard against
 * {@code null} explicitly: a {@code null} column value maps to a {@code null} entity attribute,
 * and a {@code null} entity attribute maps to a {@code null} column value.
 * Java's type system does not enforce nullability; both directions are therefore transparent to
 * {@code null} at runtime, regardless of whether the factory method can return {@code null}.
 */
// must only be public for ServiceLoader, but it is not part of the API
// tag::docu[]
public class JpaGenerator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.jpa.package";
    private static final String OPTION_REGISTER = "lazyval.jpa.register";

    private static final ClassName CONVERTER = ClassName.get("jakarta.persistence", "Converter");
    /** Applied to every attribute of the type: the registration, with registration enabled. */
    private static final AnnotationSpec AUTO_APPLIED_CONVERTER_ANNOTATION = AnnotationSpec.builder(CONVERTER)
            .addMember("autoApply", "$L", "true")
            .build();
    /** Applied where an attribute names it in {@code @Convert(converter = ...)}, with registration disabled. */
    private static final AnnotationSpec CONVERTER_ANNOTATION = AnnotationSpec.builder(CONVERTER).build();

    @Override
    public String generatorId() {
        return StockGeneratorIds.JPA;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of("jakarta.persistence.AttributeConverter");
    }

    @Override
    public Set<String> supportedOptions() {
        return Set.of(OPTION_GENERATED_PACKAGE);
    }

    @Override
    public Optional<String> registrationOption() {
        return Optional.of(OPTION_REGISTER);
    }

    @Override
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context){
        // end::docu[]

        final String jpaConverterPackage = context.generatorPackage(OPTION_GENERATED_PACKAGE, "boundary.persistence.jpa");

        AnnotationSpec converterAnnotation = context.isRegistrationEnabled()
                ? AUTO_APPLIED_CONVERTER_ANNOTATION
                : CONVERTER_ANNOTATION;

        return elements.stream().map(element -> buildAttributeConverter(element, converterAnnotation))
                .map(attributeConverterSpec -> JavaFile.builder(jpaConverterPackage, attributeConverterSpec)
                        .skipJavaLangImports(true)
                        .build())
                .map(javaFile -> new GeneratorResult.Java(new GeneratorResult.Metadata(
                        javaFile.packageName(), javaFile.typeSpec().name()),
                        javaFile.toString()));
    }

    private static TypeSpec buildAttributeConverter(ValidatedGeneratorElement validElement, AnnotationSpec converterAnnotation) {
        TypeMirror type = validElement.element().asType();
        // box() returns a reference type unchanged, so no primitive branch is needed here.
        TypeName payloadTypeName = TypeName.get(validElement.payloadType()).box();

        return TypeSpec.classBuilder(validElement.name().flatName() + "AttributeConverter")
                .addAnnotation(GeneratedStamp.forGenerator(JpaGenerator.class))
                .addAnnotation(converterAnnotation)
                .addSuperinterface(ParameterizedTypeName.get(
                        ClassName.get("jakarta.persistence", "AttributeConverter"),
                        TypeName.get(type),
                        payloadTypeName))
                .addModifiers(Modifier.PUBLIC)
                .addMethod(buildConvertToDatabaseColumn(validElement, payloadTypeName, type))
                .addMethod(buildConvertToEntityAttribute(validElement, type, payloadTypeName))
                .build();
    }

    private static MethodSpec buildConvertToEntityAttribute(ValidatedGeneratorElement validElement, TypeMirror type, TypeName payloadTypeName) {
        String parameterName = "dbValue";
        return MethodSpec.methodBuilder("convertToEntityAttribute")
                .addModifiers(Modifier.PUBLIC)
                .returns(TypeName.get(type))
                .addParameter(payloadTypeName, parameterName)
                .beginControlFlow("if(%s == null)".formatted(parameterName))
                .addStatement("return null")
                .endControlFlow()
                .addStatement("return $L", code(validElement.java().createFromBoxed(parameterName)))
                .build();
    }

    private static MethodSpec buildConvertToDatabaseColumn(ValidatedGeneratorElement validElement, TypeName payloadTypeName, TypeMirror type) {
        String parameterName = "type";
        // Jpa Converter needs to check for null due to boxing primitive types
        return MethodSpec.methodBuilder("convertToDatabaseColumn")
                .addModifiers(Modifier.PUBLIC)
                .returns(payloadTypeName)
                .addParameter(TypeName.get(type), parameterName)
                .beginControlFlow("if(%s == null)".formatted(parameterName))
                .addStatement("return null")
                .endControlFlow()
                .addStatement("return $L", code(validElement.java().read(parameterName)))
                .build();
    }
}
