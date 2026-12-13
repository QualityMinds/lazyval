package com.qualityminds.lazyval.processor.internal.codegen.beanvalidation;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.internal.codegen.GeneratedStamp;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

/**
 * Generates a {@code ValueExtractor} for each domain-primitive, delegating all constraint
 * validation back to the Bean Validation provider's built-in validators.
 *
 * <p>A single extractor unwraps the inner value so that every constraint annotation the provider
 * supports for the inner type (e.g. {@code @Email}, {@code @Pattern}, {@code @Min}, {@code @Past})
 * works transparently on the domain-primitive — including full provider-level validation logic,
 * correct flag handling, and RFC-compliant email checking.
 *
 * <p>The extractor is registered via
 * {@code META-INF/services/jakarta.validation.valueextraction.ValueExtractor} and is therefore
 * discovered automatically by any compliant Bean Validation provider (like Hibernate Validator).
 */
public class BeanValidationGenerator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.beanvalidation.package";
    private static final String OPTION_REGISTER = "lazyval.beanvalidation.register";

    private static final ClassName VALUE_EXTRACTOR =
            ClassName.get("jakarta.validation.valueextraction", "ValueExtractor");
    private static final GeneratorResult.Metadata VALUE_EXTRACTOR_SPI =
            new GeneratorResult.Metadata(VALUE_EXTRACTOR.packageName(), VALUE_EXTRACTOR.simpleName());
    private static final ClassName EXTRACTED_VALUE =
            ClassName.get("jakarta.validation.valueextraction", "ExtractedValue");
    private static final ClassName VALUE_RECEIVER =
            ClassName.get("jakarta.validation.valueextraction", "ValueExtractor", "ValueReceiver");
    private static final AnnotationSpec UNWRAP_ANNOTATION = AnnotationSpec.builder(
            ClassName.get("jakarta.validation.valueextraction", "UnwrapByDefault"))
            .build();


    @Override
    public String generatorId() {
        return StockGeneratorIds.BEAN_VALIDATION;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of("jakarta.validation.valueextraction.ValueExtractor");
    }

    @Override
    public Set<String> supportedOptions() {
        return Set.of(OPTION_GENERATED_PACKAGE);
    }

    /**
     * Registration is the {@code META-INF/services} entry per extractor. The extractors stay public either way:
     * users who register them by hand name each class, in a services file of their own or in
     * {@code Configuration#addValueExtractor}.
     */
    @Override
    public Optional<String> registrationOption() {
        return Optional.of(OPTION_REGISTER);
    }

    @Override
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context) {
        final String packageName = context.generatorPackage(OPTION_GENERATED_PACKAGE, "domain");
        List<GeneratorResult> results = new ArrayList<>();
        for (ValidatedGeneratorElement element : elements) {
            var extractor = new GeneratorResult.Metadata(packageName, element.name().flatName() + "ValueExtractor");
            results.add(buildValueExtractor(element, extractor));
            if (context.isRegistrationEnabled()) {
                results.add(new GeneratorResult.ServiceLoader(VALUE_EXTRACTOR_SPI, extractor));
            }
        }
        return results.stream();
    }

    private GeneratorResult buildValueExtractor(ValidatedGeneratorElement element, GeneratorResult.Metadata extractor) {
        TypeMirror lazyvalTypeMirror = element.element().asType();

        // The class literal in @ExtractedValue must be a reference type, which is what box() gives us
        // for a primitive payload and leaves alone for any other.
        TypeName payloadTypeForAnnotation = TypeName.get(element.payloadType()).box();

        AnnotationSpec extractedValueAnnotation = AnnotationSpec.builder(EXTRACTED_VALUE)
                .addMember("type", "$T.class", payloadTypeForAnnotation)
                .build();

        // ValueExtractor<@ExtractedValue(type = String.class) Isbn>
        TypeName annotatedLazyvalType = TypeName.get(lazyvalTypeMirror)
                .annotated(List.of(extractedValueAnnotation));
        TypeName superInterface = ParameterizedTypeName.get(VALUE_EXTRACTOR, annotatedLazyvalType);

        MethodSpec extractValues = MethodSpec.methodBuilder("extractValues")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(TypeName.get(lazyvalTypeMirror), "originalValue")
                .addParameter(VALUE_RECEIVER, "receiver")
                .beginControlFlow("if (originalValue == null)")
                .addStatement("receiver.value(null, null)")
                .addStatement("return")
                .endControlFlow()
                .addStatement("receiver.value(null, $L)", code(element.java().read("originalValue")))
                .build();

        TypeSpec extractorSpec = TypeSpec.classBuilder(extractor.className())
                .addAnnotation(GeneratedStamp.forGenerator(BeanValidationGenerator.class))
                .addAnnotation(UNWRAP_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .addSuperinterface(superInterface)
                .addMethod(extractValues)
                .build();

        JavaFile javaFile = JavaFile.builder(extractor.packageName(), extractorSpec)
                .skipJavaLangImports(true)
                .build();
        return new GeneratorResult.Java(extractor, javaFile.toString());
    }
}
