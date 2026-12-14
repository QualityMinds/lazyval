package com.qualityminds.lazyval.processor.internal.codegen.springdata;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.internal.codegen.GeneratedStamp;
import com.qualityminds.lazyval.processor.internal.codegen.MemberNames;
import com.qualityminds.lazyval.processor.internal.codegen.springdata.SpringDataStore.ConverterKind;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeMirror;
import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

/**
 * Generates Spring Data {@code Converter} read/write pairs for each domain-primitive and
 * bundles them into {@code LazyvalSpringDataConverters}, with one method per store returning its converters.
 * The {@code LazyvalSpringDataConfiguration} class registers them with the store's {@code CustomConversions}
 * bean; it is left out when registration is disabled ({@code lazyval.springdata.register}).
 *
 * <h3>Null invariants</h3>
 * Spring Data's {@code Converter} contract guarantees a non-null {@code source} argument for
 * both read and write converters; null column values are resolved by Spring Data before the
 * converter is invoked and never reach {@code convert}.
 * <p>
 * <b>Read converters:</b> if the factory method returns {@code null} for a non-null DB value
 * (e.g. a blank-string guard), Spring Data propagates {@code null} to the target property
 * silently. Java's type system provides no compile-time guarantee for this; callers must ensure
 * the target field accepts {@code null}.
 * <p>
 * <b>Write converters:</b> the payload inside a domain-primitive is always non-nullable
 * (lazyval rejects nullable payloads at compile time), so write converters always
 * return a non-null value.
 */
// must only be public for ServiceLoader, but it is not part of the API
public class SpringDataGenerator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.springdata.package";
    private static final String OPTION_REGISTER = "lazyval.springdata.register";

    private static final String CONVERTERS_CLASS_NAME = "LazyvalSpringDataConverters";
    private static final String CONFIGURATION_CLASS_NAME = "LazyvalSpringDataConfiguration";
    private static final String READ_ROLE = "ReadConverter";
    private static final String WRITE_ROLE = "WriteConverter";
    // the "Redis" infix keeps them apart from the payload converters other stores share
    private static final String REDIS_READ_ROLE = "RedisReadConverter";
    private static final String REDIS_WRITE_ROLE = "RedisWriteConverter";

    private static final String CONVERTER_FQN = "org.springframework.core.convert.converter.Converter";
    private static final String READING_CONVERTER_FQN = "org.springframework.data.convert.ReadingConverter";
    private static final String WRITING_CONVERTER_FQN = "org.springframework.data.convert.WritingConverter";

    private static final ClassName READING_CONVERTER = ClassName.get("org.springframework.data.convert", "ReadingConverter");
    private static final ClassName WRITING_CONVERTER = ClassName.get("org.springframework.data.convert", "WritingConverter");
    private static final ClassName CONVERTER = ClassName.get("org.springframework.core.convert.converter", "Converter");
    private static final ClassName CONFIGURATION = ClassName.get("org.springframework.context.annotation", "Configuration");
    private static final ClassName BEAN = ClassName.get("org.springframework.context.annotation", "Bean");

    private static final AnnotationSpec OVERRIDE_ANNOTATION = AnnotationSpec.builder(
            ClassName.get("java.lang", "Override")).build();

    @Override
    public String generatorId() {
        return StockGeneratorIds.SPRING_DATA;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of(
                "org.springframework.data.convert.ReadingConverter",
                "org.springframework.data.convert.WritingConverter");
    }

    @Override
    public Set<String> supportedOptions() {
        Set<String> options = new LinkedHashSet<>();
        options.add(OPTION_GENERATED_PACKAGE);
        for (SpringDataStore store : SpringDataStore.values()) {
            options.add(store.optionKey());
        }
        return options;
    }

    @Override
    public Optional<String> registrationOption() {
        return Optional.of(OPTION_REGISTER);
    }

    @Override
    public Set<String> supersedes() {
        return Set.of(StockGeneratorIds.CASSANDRA_CODEC, StockGeneratorIds.MONGODB_CODEC, StockGeneratorIds.REDIS_LETTUCE_CODEC);
    }

    @Override
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context) {
        EnumSet<SpringDataStore> activeStores = Arrays.stream(SpringDataStore.values())
                .filter(store -> context.isOnClasspath(store.conversionsFqn()))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(SpringDataStore.class)));
        if (activeStores.isEmpty()) {
            return Stream.empty();
        }

        final String converterPackage = context.generatorPackage(OPTION_GENERATED_PACKAGE, "boundary.persistence");

        EnumSet.complementOf(activeStores).forEach(store -> warnIfOptionSetForMissingStore(store, context));

        // EnumMap and EnumSet both iterate in declaration order, which is emission order
        Map<SpringDataStore, List<String>> userConverters = new EnumMap<>(SpringDataStore.class);
        activeStores.forEach(store -> userConverters.put(store, validateUserConverters(store, context, converterPackage)));

        // only the kinds an active store needs: a Redis-only build carries no payload converters
        Set<ConverterKind> kinds = activeStores.stream().map(SpringDataStore::converterKind)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ConverterKind.class)));
        if (!MemberNames.unique(elements, roles(kinds), context, this)) {
            return Stream.empty();
        }

        Map<ConverterKind, List<ConverterMember>> converterSpecs = new EnumMap<>(ConverterKind.class);
        kinds.forEach(kind -> converterSpecs.put(kind, buildConverters(kind, elements)));

        List<TypeSpec> redisApi = List.of();
        if (converterSpecs.containsKey(ConverterKind.BINARY)) {
            redisApi = List.of(RedisCodegen.buildRedisSerializers(elements), RedisCodegen.buildRedisCacheKeys(elements));
        }

        JavaFile convertersFile = JavaFile.builder(converterPackage,
                        buildSpringDataConverters(converterSpecs, redisApi, userConverters))
                .skipJavaLangImports(true)
                .build();
        var results = Stream.<GeneratorResult>builder()
                .add(new GeneratorResult.Java(
                        new GeneratorResult.Metadata(convertersFile.packageName(), convertersFile.typeSpec().name()),
                        convertersFile.toString()));

        if (context.isRegistrationEnabled()) {
            boolean hasConditionalOnMissingBean = context.isOnClasspath(
                    "org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean");
            ClassName convertersClass = ClassName.get(converterPackage, CONVERTERS_CLASS_NAME);
            JavaFile configFile = JavaFile.builder(converterPackage,
                            buildSpringDataConfiguration(convertersClass, activeStores, hasConditionalOnMissingBean))
                    .skipJavaLangImports(true)
                    .build();
            results.add(new GeneratorResult.Java(
                    new GeneratorResult.Metadata(configFile.packageName(), configFile.typeSpec().name()),
                    configFile.toString()));
        }
        return results.build();
    }

    private List<String> validateUserConverters(SpringDataStore store, Context context, String converterPackage) {
        String optionKey = store.optionKey();
        String raw = context.getSetting(optionKey).orElse("");
        if (raw.isBlank()) {
            return List.of();
        }
        List<String> fqns = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        List<String> valid = new ArrayList<>(fqns.size());
        for (String fqn : fqns) {
            Optional<Context.ClassInspection> inspection = context.inspectClass(fqn);
            if (inspection.isEmpty()) {
                context.logError(this, optionKey + ": class '" + fqn + "' not found on compile classpath");
                continue;
            }
            Context.ClassInspection info = inspection.get();
            boolean ok = true;
            if (!info.isAssignableTo(CONVERTER_FQN)) {
                context.logError(this, optionKey + ": class '" + fqn + "' does not implement " + CONVERTER_FQN);
                ok = false;
            }
            if (!info.isAccessibleFrom(converterPackage)) {
                context.logError(this, optionKey + ": class '" + fqn + "' is not accessible from the generated converters at package '" + converterPackage + "'");
                ok = false;
            }
            if (!info.hasAccessibleNoArgConstructor(converterPackage)) {
                context.logError(this, optionKey + ": class '" + fqn + "' must declare a no-arg constructor accessible from the generated converters at package '" + converterPackage + "'");
                ok = false;
            }
            if (!info.hasAnnotation(READING_CONVERTER_FQN) && !info.hasAnnotation(WRITING_CONVERTER_FQN)) {
                context.logError(this, optionKey + ": class '" + fqn + "' must be annotated with @ReadingConverter or @WritingConverter");
                ok = false;
            }
            if (ok) {
                valid.add(fqn);
            }
        }
        return valid;
    }

    private void warnIfOptionSetForMissingStore(SpringDataStore store, Context context) {
        context.getSetting(store.optionKey())
                .filter(v -> !v.isBlank())
                .ifPresent(v -> context.logWarning(this, store.optionKey()
                        + " is set but " + store.label() + " Spring Data is not on the classpath; the option will be ignored"));
    }

    private static List<ConverterMember> buildConverters(ConverterKind kind, NonEmptySet<ValidatedGeneratorElement> elements) {
        List<ConverterMember> converters = new ArrayList<>();
        for (ValidatedGeneratorElement element : elements) {
            switch (kind) {
                case PAYLOAD -> {
                    converters.add(ConverterMember.of(element, READ_ROLE, SpringDataGenerator::buildReadConverter));
                    converters.add(ConverterMember.of(element, WRITE_ROLE, SpringDataGenerator::buildWriteConverter));
                }
                case BINARY -> {
                    converters.add(ConverterMember.of(element, REDIS_READ_ROLE, RedisCodegen::buildRedisReadConverter));
                    converters.add(ConverterMember.of(element, REDIS_WRITE_ROLE, RedisCodegen::buildRedisWriteConverter));
                }
            }
        }
        return converters;
    }

    /** The roles of the per-type members the converter kinds bring, in all classes. */
    private static List<String> roles(Set<ConverterKind> kinds) {
        List<String> roles = new ArrayList<>();
        if (kinds.contains(ConverterKind.PAYLOAD)) {
            roles.addAll(List.of(READ_ROLE, WRITE_ROLE));
        }
        if (kinds.contains(ConverterKind.BINARY)) {
            roles.addAll(List.of(REDIS_READ_ROLE, REDIS_WRITE_ROLE));
            roles.addAll(RedisCodegen.API_ROLES);
        }
        return roles;
    }

    /**
     * A converter's private class, e.g. {@code IsbnReadConverter}, and its shared instance, handed out by e.g.
     * {@code isbnReadConverter()}.
     */
    record ConverterMember(TypeSpec implementation, MemberNames.SharedInstance shared) {

        /**
         * @param role  what the converter does, e.g. {@code ReadConverter}; names class, field and method
         * @param build builds the class from the element and the class name
         */
        static ConverterMember of(ValidatedGeneratorElement element, String role,
                                  BiFunction<ValidatedGeneratorElement, String, TypeSpec> build) {
            TypeSpec implementation = build.apply(element, MemberNames.className(element, role));
            return new ConverterMember(implementation, MemberNames.shared(element, role,
                    implementation.superinterfaces().get(0), CodeBlock.of("new $N()", implementation)));
        }
    }

    private static TypeSpec buildReadConverter(ValidatedGeneratorElement element, String className) {
        TypeMirror type = element.element().asType();
        // box() returns a reference type unchanged, so no primitive branch is needed here.
        TypeName payloadTypeName = TypeName.get(element.payloadType()).box();
        TypeName elementTypeName = TypeName.get(type);

        MethodSpec convertMethod = MethodSpec.methodBuilder("convert")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(elementTypeName)
                .addParameter(payloadTypeName, "source")
                .addStatement("return $L", code(element.java().createFromBoxed("source")))
                .build();

        return TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addAnnotation(READING_CONVERTER)
                .addSuperinterface(ParameterizedTypeName.get(CONVERTER, payloadTypeName, elementTypeName))
                .addMethod(convertMethod)
                .build();
    }

    private static TypeSpec buildWriteConverter(ValidatedGeneratorElement element, String className) {
        TypeMirror type = element.element().asType();
        // box() returns a reference type unchanged, so no primitive branch is needed here.
        TypeName payloadTypeName = TypeName.get(element.payloadType()).box();
        TypeName elementTypeName = TypeName.get(type);

        MethodSpec convertMethod = MethodSpec.methodBuilder("convert")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(payloadTypeName)
                .addParameter(elementTypeName, "source")
                .addStatement("return $L", code(element.java().read("source")))
                .build();

        return TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addAnnotation(WRITING_CONVERTER)
                .addSuperinterface(ParameterizedTypeName.get(CONVERTER, elementTypeName, payloadTypeName))
                .addMethod(convertMethod)
                .build();
    }

    /**
     * The converters per store, which users can hand to a {@code CustomConversions} of their own. Generated
     * whether or not registration is enabled.
     */
    private static TypeSpec buildSpringDataConverters(Map<ConverterKind, List<ConverterMember>> converterSpecs,
                                                      List<TypeSpec> redisApi,
                                                      Map<SpringDataStore, List<String>> userConverters) {

        TypeSpec.Builder convertersBuilder = TypeSpec.classBuilder(CONVERTERS_CLASS_NAME)
                .addAnnotation(GeneratedStamp.forGenerator(SpringDataGenerator.class))
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addJavadoc("""
                        Generated Spring Data converters, per store and per domain-primitive.
                        <p>
                        {@code $L} registers them with each store's {@code CustomConversions} bean. With registration
                        disabled, hand them to a {@code CustomConversions} bean of your own: all of a store's converters
                        at once, or the ones of single domain-primitives.
                        <p>
                        Generated by the Lazyval annotation processor. Do not modify.
                        """, CONFIGURATION_CLASS_NAME)
                .addMethod(MethodSpec.constructorBuilder().addModifiers(Modifier.PRIVATE).build());

        userConverters.forEach((store, userFqns) -> {
            if(converterSpecs.containsKey(store.converterKind())){
                var specs = converterSpecs.get(store.converterKind());
                convertersBuilder.addMethod(
                        buildConvertersMethod(store, specs, userFqns));
            }
        });

        // EnumMap iterates in declaration order, so payload converters come before the Redis ones
        converterSpecs.values().forEach(members -> members.forEach(member ->
                convertersBuilder.addField(member.shared().field()).addMethod(member.shared().accessor())));

        if (converterSpecs.containsKey(ConverterKind.BINARY)) {
            RedisCodegen.addRedisPayloadConversions(convertersBuilder);
        }

        // the public API first, then the private converters
        redisApi.forEach(convertersBuilder::addType);
        converterSpecs.values().forEach(members -> members.forEach(member -> convertersBuilder.addType(member.implementation())));

        return convertersBuilder.build();
    }

    /**
     * The registration: a {@code CustomConversions} bean per store, built from {@code LazyvalSpringDataConverters}.
     */
    private static TypeSpec buildSpringDataConfiguration(ClassName convertersClass,
                                                         Set<SpringDataStore> activeStores,
                                                         boolean hasConditionalOnMissingBean) {

        TypeSpec.Builder configBuilder = TypeSpec.classBuilder(CONFIGURATION_CLASS_NAME)
                .addAnnotation(GeneratedStamp.forGenerator(SpringDataGenerator.class))
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(CONFIGURATION)
                .addJavadoc("""
                        Generated Spring Data converter configuration.
                        <p>
                        Registers the read/write converters of {@link $T} with the appropriate Spring Data
                        store-specific conversion service.
                        <p>
                        Generated by the Lazyval annotation processor. Do not modify.
                        """, convertersClass);

        activeStores.forEach(store -> configBuilder.addMethod(buildBeanMethod(
                store, convertersClass, hasConditionalOnMissingBean)));

        if (activeStores.contains(SpringDataStore.REDIS)) {
            configBuilder.addMethod(RedisCodegen.buildRedisSimpleTypesPostProcessor());
        }

        return configBuilder.build();
    }

    private static MethodSpec buildBeanMethod(SpringDataStore store, ClassName convertersClass,
                                              boolean hasConditionalOnMissingBean) {
        MethodSpec.Builder beanMethod = MethodSpec.methodBuilder(store.beanName())
                .addAnnotation(BEAN)
                .addModifiers(Modifier.PUBLIC)
                .returns(store.conversionsType());

        if (hasConditionalOnMissingBean) {
            beanMethod.addAnnotation(ClassName.get(
                    "org.springframework.boot.autoconfigure.condition", "ConditionalOnMissingBean"));
        }

        store.construction().parameters().forEach(beanMethod::addParameter);
        store.construction().addReturnStatement(beanMethod, store.conversionsType(),
                CodeBlock.of("$T.$N()", convertersClass, store.convertersMethod()));

        return beanMethod.build();
    }

    private static MethodSpec buildConvertersMethod(SpringDataStore store, List<ConverterMember> generated,
                                                    List<String> userFqns) {
        String conversions = store.conversionsType().simpleName();
        String convertersCall = CONVERTERS_CLASS_NAME + "." + store.convertersMethod() + "()";
        MethodSpec.Builder convertersMethod = MethodSpec.methodBuilder(store.convertersMethod())
                .addJavadoc("The converters for {@code $L}, e.g. {@code $L}.\n",
                        conversions, store.construction().example(conversions, convertersCall))
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(ParameterizedTypeName.get(ClassName.get("java.util", "List"), converterWildcard()));
        if (!userFqns.isEmpty()) {
            convertersMethod.addJavadoc("<p>\nStarts with the ones configured via {@code $L}, which take precedence over the generated\nones.\n",
                    store.optionKey());
        }
        addConverterListStatement(convertersMethod, generated, userFqns, store.optionKey());
        return convertersMethod.build();
    }

    private static TypeName converterWildcard() {
        return ParameterizedTypeName.get(CONVERTER,
                WildcardTypeName.subtypeOf(Object.class), WildcardTypeName.subtypeOf(Object.class));
    }

    private static void addConverterListStatement(MethodSpec.Builder convertersMethod, List<ConverterMember> generated,
                                                  List<String> userFqns, String userOptionKey) {
        // CustomConversions registers the first converter for a type pair last, so it wins: the user's come first
        List<String> entries = new ArrayList<>();
        userFqns.forEach(fqn -> entries.add("new " + fqn + "()"));
        generated.forEach(member -> entries.add(member.shared().accessor().name() + "()"));
        String userComment = userFqns.isEmpty() ? "" : "    // user-supplied via " + userOptionKey + ":\n";
        convertersMethod.addStatement("return $T.of(\n" + userComment + "    " + String.join(",\n    ", entries) + "\n)",
                ClassName.get("java.util", "List"));
    }
}
