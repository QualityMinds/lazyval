package com.qualityminds.lazyval.processor.internal.codegen.cassandra;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.collections.NonEmptySet;
import com.qualityminds.lazyval.processor.internal.codegen.GeneratedStamp;
import com.qualityminds.lazyval.processor.internal.codegen.MemberNames;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.GeneratorResult;
import com.qualityminds.lazyval.processor.spi.StockGeneratorIds;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeMirror;
import java.util.*;
import java.util.stream.Stream;

import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

/**
 * Generates a DataStax {@code MappingCodec} for each domain-primitive, grouped into a
 * {@code LazyvalCassandraCodecs} utility class.
 *
 * <h3>Null invariants</h3>
 * The DataStax driver decodes a CQL {@code NULL} column to {@code null} and passes it
 * directly to {@code innerToOuter}. Both {@code innerToOuter} and {@code outerToInner}
 * guard against {@code null} explicitly and propagate it as-is without invoking the factory.
 * Java's type system does not enforce nullability on the generated methods; the
 * {@code GenericType} constructor argument always carries the non-nullable Java class,
 * regardless of whether the factory method can return {@code null}.
 */
// must only be public for ServiceLoader, but it is not part of the API
public class CassandraCodecGenerator implements Generator {

    private static final String OPTION_GENERATED_PACKAGE = "lazyval.cassandra.package";
    private static final String OPTION_USER_CODECS = "lazyval.cassandra.codecs";
    private static final String OPTION_REGISTER = "lazyval.cassandra.register";

    private static final String CODECS_CLASS_NAME = "LazyvalCassandraCodecs";
    private static final String CODEC_PROVIDER_CLASS_NAME = "LazyvalCassandraCodecProvider";
    private static final String CODEC_ROLE = "Codec";
    private static final String QUARKUS_CQL_SESSION_FQN = "com.datastax.oss.quarkus.runtime.api.session.QuarkusCqlSession";
    private static final String QUARKUS_CASSANDRA_CODEC_PROVIDER_FQN = "com.datastax.oss.quarkus.runtime.api.config.CassandraCodecProvider";

    private static final String TYPE_CODEC_FQN = "com.datastax.oss.driver.api.core.type.codec.TypeCodec";

    private static final ClassName MAPPING_CODEC = ClassName.get("com.datastax.oss.driver.api.core.type.codec", "MappingCodec");
    private static final ClassName TYPE_CODECS = ClassName.get("com.datastax.oss.driver.api.core.type.codec", "TypeCodecs");
    private static final ClassName GENERIC_TYPE = ClassName.get("com.datastax.oss.driver.api.core.type.reflect", "GenericType");
    private static final ClassName TYPE_CODEC = ClassName.get("com.datastax.oss.driver.api.core.type.codec", "TypeCodec");
    private static final ClassName SYSTEM = ClassName.get("java.lang", "System");
    private static final ClassName SYSTEM_LOGGER = ClassName.get("java.lang", "System", "Logger");
    private static final ClassName SYSTEM_LOGGER_LEVEL = ClassName.get("java.lang", "System", "Logger", "Level");
    private static final ClassName JAVA_LANG_CLASS = ClassName.get("java.lang", "Class");
    private static final AnnotationSpec OVERRIDE_ANNOTATION = AnnotationSpec.builder(
            ClassName.get("java.lang", "Override")).build();
    private static final AnnotationSpec QUARKUS_CASSANDRA_CODEC_PROVIDER = AnnotationSpec.builder(
            ClassName.get("com.datastax.oss.quarkus.runtime.api.config", "CassandraCodecProvider")).build();

    /**
     * Maps Java type names to their corresponding {@code TypeCodecs} constant names.
     * <p>
     * This mapping is necessary because the generated {@code MappingCodec} subclasses require a
     * compile-time reference to a specific {@code TypeCodecs} constant (e.g., {@code TypeCodecs.TEXT})
     * in their constructor call. Since the DataStax driver uses CQL type names for its constants
     * rather than Java type names, and there is no {@code TypeCodecs.forJavaType(Class)} lookup method,
     * we need an explicit mapping. Many CQL type names differ from their Java counterparts
     * (e.g., {@code long} &rarr; {@code BIGINT}, {@code Instant} &rarr; {@code TIMESTAMP},
     * {@code BigInteger} &rarr; {@code VARINT}).
     */
    private static final Map<String, String> TYPE_CODEC_MAP = Map.ofEntries(
            Map.entry("java.lang.String", "TEXT"),
            Map.entry("int", "INT"),
            Map.entry("java.lang.Integer", "INT"),
            Map.entry("long", "BIGINT"),
            Map.entry("java.lang.Long", "BIGINT"),
            Map.entry("double", "DOUBLE"),
            Map.entry("java.lang.Double", "DOUBLE"),
            Map.entry("float", "FLOAT"),
            Map.entry("java.lang.Float", "FLOAT"),
            Map.entry("boolean", "BOOLEAN"),
            Map.entry("java.lang.Boolean", "BOOLEAN"),
            Map.entry("short", "SMALLINT"),
            Map.entry("java.lang.Short", "SMALLINT"),
            Map.entry("byte", "TINYINT"),
            Map.entry("java.lang.Byte", "TINYINT"),
            Map.entry("java.time.LocalDate", "DATE"),
            Map.entry("java.time.LocalTime", "TIME"),
            Map.entry("java.time.Instant", "TIMESTAMP"),
            Map.entry("java.util.UUID", "UUID"),
            Map.entry("java.math.BigDecimal", "DECIMAL"),
            Map.entry("java.math.BigInteger", "VARINT"),
            Map.entry("java.net.InetAddress", "INET"),
            Map.entry("java.nio.ByteBuffer", "BLOB")
    );

    @Override
    public String generatorId() {
        return StockGeneratorIds.CASSANDRA_CODEC;
    }

    @Override
    public Set<String> requiredClasspath() {
        return Set.of("com.datastax.oss.driver.api.core.type.codec.MappingCodec");
    }

    @Override
    public Set<String> supportedOptions() {
        return Set.of(OPTION_GENERATED_PACKAGE, OPTION_USER_CODECS);
    }

    @Override
    public Optional<String> registrationOption() {
        return Optional.of(OPTION_REGISTER);
    }

    @Override
    public Stream<GeneratorResult> generate(NonEmptySet<ValidatedGeneratorElement> elements, Context context) {
        final String codecPackage = context.generatorPackage(OPTION_GENERATED_PACKAGE, "boundary.persistence.cassandra");
        if (!MemberNames.unique(elements, context, this)) {
            return Stream.empty();
        }

        List<String> userCodecFqns = validateUserCodecs(context, codecPackage);

        List<ValidatedGeneratorElement> orderedElements = new ArrayList<>();
        List<GeneratorResult> results = new ArrayList<>();
        List<TypeSpec> codecSpecs = new ArrayList<>();

        for (ValidatedGeneratorElement element : elements) {
            String typeCodecConstant = resolveTypeCodecConstant(element);
            orderedElements.add(element);
            codecSpecs.add(buildMappingCodec(element, typeCodecConstant));
        }

        if (!codecSpecs.isEmpty()) {
            TypeSpec utilitySpec = buildCodecsUtility(orderedElements, codecSpecs, userCodecFqns);
            JavaFile utilityFile = JavaFile.builder(codecPackage, utilitySpec)
                    .skipJavaLangImports(true)
                    .build();
            results.add(new GeneratorResult.Java(
                    new GeneratorResult.Metadata(utilityFile.packageName(), utilityFile.typeSpec().name()),
                    utilityFile.toString()));

            if (context.isRegistrationEnabled() && context.isOnClasspath(QUARKUS_CQL_SESSION_FQN)) {
                quarkusRegistration(context, codecPackage).ifPresent(results::add);
            }
        }

        return results.stream();
    }

    private List<String> validateUserCodecs(Context context, String codecPackage) {
        String raw = context.getSetting(OPTION_USER_CODECS).orElse("");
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
                context.logError(this, OPTION_USER_CODECS + ": class '" + fqn + "' not found on compile classpath");
                continue;
            }
            Context.ClassInspection info = inspection.get();
            boolean ok = true;
            if (!info.isAssignableTo(TYPE_CODEC_FQN)) {
                context.logError(this, OPTION_USER_CODECS + ": class '" + fqn + "' does not implement " + TYPE_CODEC_FQN);
                ok = false;
            }
            if (!info.isAccessibleFrom(codecPackage)) {
                context.logError(this, OPTION_USER_CODECS + ": class '" + fqn + "' is not accessible from the generated codecs at package '" + codecPackage + "'");
                ok = false;
            }
            if (!info.hasAccessibleNoArgConstructor(codecPackage)) {
                context.logError(this, OPTION_USER_CODECS + ": class '" + fqn + "' must declare a no-arg constructor accessible from the generated codecs at package '" + codecPackage + "'");
                ok = false;
            }
            if (ok) {
                valid.add(fqn);
            }
        }
        return valid;
    }

    private String resolveTypeCodecConstant(ValidatedGeneratorElement element) {
        String typeName = element.payloadType().toString();
        return Objects.requireNonNull(
                TYPE_CODEC_MAP.get(typeName),
                () -> "No TypeCodecs constant mapping for payload type '" + typeName + "'");
    }

    private TypeSpec buildMappingCodec(ValidatedGeneratorElement element, String typeCodecConstant) {
        TypeMirror type = element.element().asType();
        // box() returns a reference type unchanged, so no primitive branch is needed here.
        TypeName payloadTypeName = TypeName.get(element.payloadType()).box();
        TypeName elementTypeName = TypeName.get(type);

        String codecClassName = element.name().flatName() + CODEC_ROLE;

        MethodSpec constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addStatement("super($T.$L, $T.of($T.class))", TYPE_CODECS, typeCodecConstant, GENERIC_TYPE, elementTypeName)
                .build();

        MethodSpec innerToOuter = MethodSpec.methodBuilder("innerToOuter")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PROTECTED)
                .returns(elementTypeName)
                .addParameter(ParameterSpec.builder(payloadTypeName, "value").build())
                .beginControlFlow("if (value == null)")
                .addStatement("return null")
                .endControlFlow()
                .addStatement("return $L", code(element.java().createFromBoxed("value")))
                .build();

        MethodSpec outerToInner = MethodSpec.methodBuilder("outerToInner")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PROTECTED)
                .returns(payloadTypeName)
                .addParameter(ParameterSpec.builder(elementTypeName, "value").build())
                .beginControlFlow("if (value == null)")
                .addStatement("return null")
                .endControlFlow()
                .addStatement("return $L", code(element.java().read("value")))
                .build();

        return TypeSpec.classBuilder(codecClassName)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .superclass(ParameterizedTypeName.get(MAPPING_CODEC, payloadTypeName, elementTypeName))
                .addMethod(constructor)
                .addMethod(innerToOuter)
                .addMethod(outerToInner)
                .build();
    }

    private static TypeSpec buildCodecsUtility(List<ValidatedGeneratorElement> elements,
                                               List<TypeSpec> codecSpecs,
                                               List<String> userCodecFqns) {
        List<MemberNames.SharedInstance> codecs = new ArrayList<>(elements.size());
        for (int i = 0; i < elements.size(); i++) {
            codecs.add(MemberNames.shared(elements.get(i), CODEC_ROLE,
                    ParameterizedTypeName.get(TYPE_CODEC, TypeName.get(elements.get(i).element().asType())),
                    CodeBlock.of("new $N()", codecSpecs.get(i))));
        }

        MethodSpec.Builder allMethod = MethodSpec.methodBuilder("all")
                .addJavadoc("""
                                Returns an array of all generated {@link $T}s for lazyval wrapper types.
                                <p>
                                Use this method to register all codecs at once, e.g.:
                                <pre>{@code
                                CqlSession session = CqlSession.builder()
                                    .addTypeCodecs(LazyvalCassandraCodecs.all())
                                    .build();
                                }</pre>
                                <p>
                                User-supplied codecs configured via {@code lazyval.cassandra.codecs} are
                                appended to the array so they take precedence in DataStax's last-registered-wins
                                resolution.

                                @return an array containing one codec instance per generated wrapper type,
                                followed by one instance of each user-supplied codec
                                """,
                        TYPE_CODEC)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(ArrayTypeName.of(ParameterizedTypeName.get(TYPE_CODEC, WildcardTypeName.subtypeOf(Object.class))));

        StringBuilder arrayInit = new StringBuilder("return new $T[] {\n");
        for (int i = 0; i < codecs.size(); i++) {
            arrayInit.append("    ").append(codecs.get(i).accessor().name()).append("()");
            if (i < codecs.size() - 1 || !userCodecFqns.isEmpty()) {
                arrayInit.append(",");
            }
            arrayInit.append("\n");
        }
        for (int i = 0; i < userCodecFqns.size(); i++) {
            arrayInit.append("    new ").append(userCodecFqns.get(i)).append("()");
            if (i < userCodecFqns.size() - 1) {
                arrayInit.append(",");
            }
            arrayInit.append("\n");
        }
        arrayInit.append("}");
        allMethod.addStatement(arrayInit.toString(), TYPE_CODEC);

        var builder = TypeSpec.classBuilder(CODECS_CLASS_NAME)
                .addJavadoc("""
                        DataStax {@link $T}s for the domain-primitives: all of them via {@link #all()}, or the one
                        of a single domain-primitive, e.g. {@code $L()}.
                        """, TYPE_CODEC, codecs.get(0).accessor().name())
                .addAnnotation(GeneratedStamp.forGenerator(CassandraCodecGenerator.class))
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .build())
                .addMethod(allMethod.build());
        codecs.forEach(codec -> builder.addField(codec.field()).addMethod(codec.accessor()));

        if (!userCodecFqns.isEmpty()) {
            builder.addStaticBlock(buildOverrideDetectionBlock(elements, userCodecFqns));
        }

        codecSpecs.forEach(builder::addType);

        return builder.build();
    }

    /**
     * The registration with the Cassandra-Quarkus extension: a class handing {@code LazyvalCassandraCodecs.all()}
     * to the extension, which finds {@code @CassandraCodecProvider} methods at build time. A class of its own rather
     * than an annotation on {@code all()}, so that {@code LazyvalCassandraCodecs} is the same whether or not
     * registration is enabled.
     * <p>
     * Extensions before 1.5.0 lack {@code @CassandraCodecProvider}, so there is nothing to register with.
     */
    private Optional<GeneratorResult> quarkusRegistration(Context context, String codecPackage) {
        if (!context.isOnClasspath(QUARKUS_CASSANDRA_CODEC_PROVIDER_FQN)) {
            context.logError(this, "Your version of the Cassandra-Quarkus extension does not support codec-registration. Please use at least 1.5.0.");
            return Optional.empty();
        }

        ClassName codecsClass = ClassName.get(codecPackage, CODECS_CLASS_NAME);
        MethodSpec codecs = MethodSpec.methodBuilder("codecs")
                .addAnnotation(QUARKUS_CASSANDRA_CODEC_PROVIDER)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(ArrayTypeName.of(ParameterizedTypeName.get(TYPE_CODEC, WildcardTypeName.subtypeOf(Object.class))))
                .addStatement("return $T.all()", codecsClass)
                .build();

        TypeSpec provider = TypeSpec.classBuilder(CODEC_PROVIDER_CLASS_NAME)
                .addJavadoc("Hands {@link $T#all()} to the Cassandra-Quarkus extension, which registers the codecs with its session.\n", codecsClass)
                .addAnnotation(GeneratedStamp.forGenerator(CassandraCodecGenerator.class))
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .build())
                .addMethod(codecs)
                .build();
        JavaFile providerFile = JavaFile.builder(codecPackage, provider)
                .skipJavaLangImports(true)
                .build();
        return Optional.of(new GeneratorResult.Java(
                new GeneratorResult.Metadata(providerFile.packageName(), providerFile.typeSpec().name()),
                providerFile.toString()));
    }

    private static CodeBlock buildOverrideDetectionBlock(List<ValidatedGeneratorElement> elements,
                                                         List<String> userCodecFqns) {
        ClassName setClass = ClassName.get("java.util", "Set");

        StringBuilder generatedSetInit = new StringBuilder("$T<$T<?>> generatedTypes = $T.of(\n");
        for (int i = 0; i < elements.size(); i++) {
            generatedSetInit.append("    ").append(elements.get(i).name().nestedName()).append(".class");
            if (i < elements.size() - 1) {
                generatedSetInit.append(",");
            }
            generatedSetInit.append("\n");
        }
        generatedSetInit.append(")");

        StringBuilder userCodecArrayInit = new StringBuilder("$T<?>[] userCodecs = new $T<?>[] {\n");
        for (int i = 0; i < userCodecFqns.size(); i++) {
            userCodecArrayInit.append("    new ").append(userCodecFqns.get(i)).append("()");
            if (i < userCodecFqns.size() - 1) {
                userCodecArrayInit.append(",");
            }
            userCodecArrayInit.append("\n");
        }
        userCodecArrayInit.append("}");

        return CodeBlock.builder()
                .addStatement("$T logger = $T.getLogger(LazyvalCassandraCodecs.class.getName())", SYSTEM_LOGGER, SYSTEM)
                .addStatement(generatedSetInit.toString(), setClass, JAVA_LANG_CLASS, setClass)
                .addStatement(userCodecArrayInit.toString(), TYPE_CODEC, TYPE_CODEC)
                .beginControlFlow("for ($T<?> userCodec : userCodecs)", TYPE_CODEC)
                .beginControlFlow("if (generatedTypes.contains(userCodec.getJavaType().getRawType()))")
                .addStatement(
                        "logger.log($T.INFO, () -> \"User-supplied codec \" + userCodec.getClass().getName() "
                                + "+ \" overrides the generated codec for \" + userCodec.getJavaType().getRawType().getName())",
                        SYSTEM_LOGGER_LEVEL)
                .endControlFlow()
                .endControlFlow()
                .build();
    }

}
