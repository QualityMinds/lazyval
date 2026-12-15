package com.qualityminds.lazyval.processor.internal.codegen.jackson;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.JavaFile;
import com.palantir.javapoet.TypeName;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.internal.codegen.MemberNames;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.qualityminds.lazyval.processor.spi.GeneratorResult.Metadata;

public class Jackson2Generator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.jackson.package";
    private static final String OPTION_REGISTER = "lazyval.jackson.register";

    private static final GeneratorConfig VERSION = GeneratorConfig.JACKSON_2;
    private final JacksonCodegen codegen = new JacksonCodegen(VERSION);

    @Override
    public String generatorId() {
        return StockGeneratorIds.JACKSON_2;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of("com.fasterxml.jackson.databind.Module");
    }

    @Override
    public Set<String> supportedOptions() {
        return Set.of(OPTION_GENERATED_PACKAGE);
    }

    @Override
    public Optional<String> registrationOption() {
        return Optional.of(OPTION_REGISTER);
    }

    @SuppressWarnings("DuplicatedCode")
    @Override
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context) {
        if (!MemberNames.unique(elements, JacksonCodegen.ROLES, context, this)) {
            return Stream.empty();
        }

        List<TypeName> elementTypes = new ArrayList<>(elements.size());
        List<JacksonCodegen.Member> serializers = new ArrayList<>(elements.size());
        List<JacksonCodegen.Member> deserializers = new ArrayList<>(elements.size());
        elements.forEach(element -> {
            elementTypes.add(TypeName.get(element.element().asType()));
            serializers.add(codegen.generateSerializer(element));
            deserializers.add(codegen.generateDeserializer(element));
        });

        var typeSpec = codegen.generateModule(elementTypes, serializers, deserializers);

        final String packageName = context.generatorPackage(OPTION_GENERATED_PACKAGE, null);

        final JavaFile javaFile = JavaFile.builder(packageName, typeSpec)
                .skipJavaLangImports(true)
                .build();
        var fileMetadata = new Metadata(javaFile.packageName(), javaFile.typeSpec().name());
        var results = Stream.<GeneratorResult>builder()
                .add(new GeneratorResult.Java(fileMetadata, javaFile.toString()));
        if (context.isRegistrationEnabled()) {
            results.add(new GeneratorResult.ServiceLoader(
                    new Metadata(VERSION.spiPackage(), VERSION.spiClass()),
                    fileMetadata));
            codegen.generateQuarkusCustomizer(ClassName.get(packageName, typeSpec.name()), context)
                    .map(customizer -> JavaFile.builder(packageName, customizer).skipJavaLangImports(true).build())
                    .ifPresent(customizerFile -> results.add(new GeneratorResult.Java(
                            new Metadata(customizerFile.packageName(), customizerFile.typeSpec().name()),
                            customizerFile.toString())));
        }
        return results.build();
    }
}
