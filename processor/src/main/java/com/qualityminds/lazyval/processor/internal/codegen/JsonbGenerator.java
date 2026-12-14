package com.qualityminds.lazyval.processor.internal.codegen;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.qualityminds.lazyval.processor.spi.GeneratorResult.Metadata;
import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

// must only be public for ServiceLoader, but it is not part of the API
public class JsonbGenerator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.jsonb.package";
    private static final String OPTION_REGISTER = "lazyval.jsonb.register";

    private static final String JSONB_ADAPTER_PACKAGE = "jakarta.json.bind.adapter";
    private static final String JSONB_CONFIG_PACKAGE = "jakarta.json.bind";
    private static final String JAXRS_PROVIDER_PACKAGE = "jakarta.ws.rs.ext";
    private static final String CONTEXT_RESOLVER_FQCN = "jakarta.ws.rs.ext.ContextResolver";
    private static final String QUARKUS_CUSTOMIZER_FQCN = "io.quarkus.jsonb.JsonbConfigCustomizer";
    private static final String QUARKUS_CUSTOMIZER_PACKAGE = "io.quarkus.jsonb";
    private static final String ADAPTER_ROLE = "Adapter";
    private static final ClassName JSONB_ADAPTER = ClassName.get(JSONB_ADAPTER_PACKAGE, "JsonbAdapter");

    private static final AnnotationSpec OVERRIDE_ANNOTATION = AnnotationSpec.builder(
            ClassName.get("java.lang", "Override")).build();


    @Override
    public String generatorId() {
        return StockGeneratorIds.JSONB;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of("jakarta.json.bind.adapter.JsonbAdapter");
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
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context) {
        if (!MemberNames.unique(elements, List.of(ADAPTER_ROLE), context, this)) {
            return Stream.empty();
        }

        List<TypeSpec> adapters = new ArrayList<>(elements.size());
        List<MemberNames.SharedInstance> shared = new ArrayList<>(elements.size());
        elements.forEach(element -> {
            TypeSpec adapter = generateAdapter(element);
            adapters.add(adapter);
            shared.add(MemberNames.shared(element, ADAPTER_ROLE, adapter.superinterfaces().get(0),
                    CodeBlock.of("new $N()", adapter)));
        });

        var typeSpec = generateProvider(adapters, shared);

        final String packageName = context.generatorPackage(OPTION_GENERATED_PACKAGE, null);

        final JavaFile javaFile = JavaFile.builder(packageName, typeSpec)
                .skipJavaLangImports(true)
                .build();
        var fileMetadata = new Metadata(javaFile.packageName(), javaFile.typeSpec().name());

        var results = Stream.<GeneratorResult>builder();
        results.add(new GeneratorResult.Java(fileMetadata, javaFile.toString()));

        if (context.isRegistrationEnabled()) {
            // On Quarkus the JsonbConfigCustomizer is the idiomatic registration path;
            // a JAX-RS ContextResolver would double-register the same adapters via REST-easy.
            TypeSpec registrationSpec = null;
            if (context.isOnClasspath(QUARKUS_CUSTOMIZER_FQCN)) {
                registrationSpec = generateQuarkusCustomizer(fileMetadata);
            } else if (context.isOnClasspath(CONTEXT_RESOLVER_FQCN)) {
                registrationSpec = generateContextResolver(fileMetadata);
            }
            if (registrationSpec != null) {
                var registrationFile = JavaFile.builder(packageName, registrationSpec)
                        .skipJavaLangImports(true)
                        .build();
                var registrationMetadata = new Metadata(registrationFile.packageName(), registrationFile.typeSpec().name());
                results.add(new GeneratorResult.Java(registrationMetadata, registrationFile.toString()));
            }
        }

        return results.build();
    }

    private static TypeSpec generateAdapter(ValidatedGeneratorElement element) {
        var elementType = TypeName.get(element.element().asType());
        var adapterName = MemberNames.className(element, ADAPTER_ROLE);

        // For JsonbAdapter<Original, Adapted>, Adapted must be a reference type — which box() gives
        // us for a primitive payload and leaves alone for any other.
        TypeName adaptedType = TypeName.get(element.payloadType()).box();

        var adaptToJson = MethodSpec.methodBuilder("adaptToJson")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(adaptedType)
                .addParameter(elementType, "obj")
                .addException(Exception.class)
                .addStatement("return $L", code(element.java().read("obj")))
                .build();

        var adaptFromJson = MethodSpec.methodBuilder("adaptFromJson")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(elementType)
                .addParameter(adaptedType, "value")
                .addException(Exception.class)
                .addStatement("return $L", code(element.java().createFromBoxed("value")))
                .build();

        return TypeSpec.classBuilder(adapterName)
                .addAnnotation(GeneratedStamp.forGenerator(JsonbGenerator.class))
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addSuperinterface(ParameterizedTypeName.get(JSONB_ADAPTER, elementType, adaptedType))
                .addMethod(adaptToJson)
                .addMethod(adaptFromJson)
                .build();
    }

    private static TypeSpec generateContextResolver(Metadata adaptersMetadata) {
        var contextResolverType = ClassName.get(JAXRS_PROVIDER_PACKAGE, "ContextResolver");
        var jsonbType = ClassName.get(JSONB_CONFIG_PACKAGE, "Jsonb");
        var jsonbBuilderType = ClassName.get(JSONB_CONFIG_PACKAGE, "JsonbBuilder");
        var adaptersType = ClassName.get(adaptersMetadata.packageName(), adaptersMetadata.className());
        var providerAnnotation = AnnotationSpec.builder(ClassName.get(JAXRS_PROVIDER_PACKAGE, "Provider")).build();

        // Jsonb instances are expensive to create and thread-safe per the JSON-B spec, so the
        // resolver caches a single instance instead of rebuilding it on every JAX-RS lookup.
        var jsonbField = FieldSpec.builder(jsonbType, "jsonb", Modifier.PRIVATE, Modifier.FINAL)
                .initializer("$T.create($T.config())", jsonbBuilderType, adaptersType)
                .build();

        var getContextMethod = MethodSpec.methodBuilder("getContext")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(jsonbType)
                .addParameter(ParameterizedTypeName.get(ClassName.get(Class.class), WildcardTypeName.subtypeOf(Object.class)), "type")
                .addStatement("return this.jsonb")
                .build();

        return TypeSpec.classBuilder("LazyvalJsonbContextResolver")
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(GeneratedStamp.forGenerator(JsonbGenerator.class))
                .addAnnotation(providerAnnotation)
                .addSuperinterface(ParameterizedTypeName.get(contextResolverType, jsonbType))
                .addField(jsonbField)
                .addMethod(getContextMethod)
                .build();
    }

    private static TypeSpec generateProvider(List<TypeSpec> adapters, List<MemberNames.SharedInstance> shared) {
        var configType = ClassName.get(JSONB_CONFIG_PACKAGE, "JsonbConfig");
        var adapterArrayType = ArrayTypeName.of(JSONB_ADAPTER);

        var adaptersMethod = MethodSpec.methodBuilder("adapters")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(adapterArrayType);

        var codeBuilder = CodeBlock.builder().add("return new $T{\n", adapterArrayType);
        for (int i = 0; i < shared.size(); i++) {
            codeBuilder.add("    $N()", shared.get(i).accessor());
            if (i < shared.size() - 1) {
                codeBuilder.add(",");
            }
            codeBuilder.add("\n");
        }
        codeBuilder.add("}");
        adaptersMethod.addStatement(codeBuilder.build());

        var configMethod = MethodSpec.methodBuilder("config")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(configType)
                .addStatement("return new $T().withAdapters(adapters())", configType)
                .build();

        var providerBuilder = TypeSpec.classBuilder("LazyvalJsonbAdapters")
                .addJavadoc("""
                        JSON-B adapters for the domain-primitives: all of them via {@link #adapters()} or {@link #config()},
                        or the one of a single domain-primitive, e.g. {@code $N()}.
                        """, shared.get(0).accessor())
                .addModifiers(Modifier.PUBLIC)
                .addMethod(adaptersMethod.build())
                .addMethod(configMethod);
        shared.forEach(adapter -> providerBuilder.addField(adapter.field()).addMethod(adapter.accessor()));

        adapters.forEach(providerBuilder::addType);

        return providerBuilder.build();
    }

    /**
     * The CDI bean applying the adapters to the {@code JsonbConfig} of Quarkus. A class of its own rather than
     * {@code LazyvalJsonbAdapters} itself, so that the adapters class is the same whether or not registration is
     * enabled.
     */
    private static TypeSpec generateQuarkusCustomizer(Metadata adaptersMetadata) {
        var configType = ClassName.get(JSONB_CONFIG_PACKAGE, "JsonbConfig");
        var adaptersType = ClassName.get(adaptersMetadata.packageName(), adaptersMetadata.className());

        var customizeMethod = MethodSpec.methodBuilder("customize")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(TypeName.VOID)
                .addParameter(configType, "jsonbConfig")
                .addStatement("jsonbConfig.withAdapters($T.adapters())", adaptersType)
                .build();

        return TypeSpec.classBuilder("LazyvalJsonbConfigCustomizer")
                .addJavadoc("Applies {@link $T#adapters()} to the {@code JsonbConfig} of Quarkus.\n", adaptersType)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(GeneratedStamp.forGenerator(JsonbGenerator.class))
                .addAnnotation(AnnotationSpec.builder(ClassName.get("jakarta.inject", "Singleton")).build())
                .addSuperinterface(ClassName.get(QUARKUS_CUSTOMIZER_PACKAGE, "JsonbConfigCustomizer"))
                .addMethod(customizeMethod)
                .build();
    }
}
