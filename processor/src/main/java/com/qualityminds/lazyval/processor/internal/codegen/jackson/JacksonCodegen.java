package com.qualityminds.lazyval.processor.internal.codegen.jackson;

import com.palantir.javapoet.*;
import com.qualityminds.lazyval.processor.internal.codegen.GeneratedStamp;
import com.qualityminds.lazyval.processor.internal.codegen.MemberNames;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.naming.Payload;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import java.util.List;
import java.util.Optional;
import static com.qualityminds.lazyval.processor.internal.codegen.JavaPoetExprs.code;

/**
 * Shared code-generation logic for Jackson serializer/deserializer modules.
 * Parameterized by {@link GeneratorConfig} to handle Jackson 2 vs 3 differences.
 *
 * <h3>Null invariants</h3>
 * <b>Serializer:</b> Jackson never calls {@code serialize} for a {@code null} value; null is
 * intercepted upstream at the property-binding level. The generated {@code serialize(DomainType)}
 * method therefore always receives a non-null argument and does not need to guard against null.
 * <p>
 * <b>Deserializer:</b> Jackson never calls {@code deserialize} for a JSON {@code null} token;
 * null tokens are resolved upstream before the deserializer is invoked. The delegate for a reference
 * payload can still return {@code null} for another token, which yields a {@code null} domain-primitive.
 * The factory method is therefore always called with a non-null raw value.
 * Java's type system provides no compile-time guarantee: if the factory returns {@code null}
 * for a non-null input (e.g. a blank-string guard), Jackson sets {@code null} on the target
 * field silently without throwing. If the target field is a non-nullable type, a
 * {@code NullPointerException} will be thrown at access time, not during deserialization.
 */
final class JacksonCodegen {

    private static final AnnotationSpec OVERRIDE_ANNOTATION = AnnotationSpec.builder(
            ClassName.get("java.lang", "Override")).build();
    private static final ClassName QUARKUS_OBJECT_MAPPER_CUSTOMIZER = ClassName.get("io.quarkus.jackson", "ObjectMapperCustomizer");
    private static final String SERIALIZER_ROLE = "Serializer";
    private static final String DESERIALIZER_ROLE = "Deserializer";
    /** The roles of the module's per-type members. */
    static final List<String> ROLES = List.of(SERIALIZER_ROLE, DESERIALIZER_ROLE);

    private final GeneratorConfig generatorConfig;

    JacksonCodegen(GeneratorConfig generatorConfig) {
        this.generatorConfig = generatorConfig;
    }

    /**
     * A (de)serializer's private class and its shared instance, handed out by e.g. {@code isbnSerializer()}.
     */
    record Member(TypeSpec implementation, MemberNames.SharedInstance shared) {}

    Member generateSerializer(ValidatedGeneratorElement element) {
        var elementType = TypeName.get(element.element().asType());
        var serializerName = MemberNames.className(element, SERIALIZER_ROLE);

        var serializeMethod = MethodSpec.methodBuilder("serialize")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(TypeName.VOID)
                .addParameter(elementType, "value")
                .addParameter(generatorConfig.jsonGenerator(), "gen")
                .addParameter(generatorConfig.serializerProvider(), "provider");

        if (generatorConfig.deserializerDeclaresExceptions()) {
            serializeMethod.addException(ClassName.get("java.io", "IOException"));
        }

        var builder = TypeSpec.classBuilder(serializerName)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .superclass(ParameterizedTypeName.get(generatorConfig.stdSerializer(), elementType));

        if (element.payload() instanceof Payload.Primitive primitive) {
            // Exhaustive over Kind on purpose: no default arm, so adding a primitive kind is a
            // compile error here rather than a silent fall-through to writeString.
            String writeStatement = switch (primitive.kind()) {
                case INT, LONG, SHORT, FLOAT, DOUBLE -> "gen.writeNumber($L)";
                case BOOLEAN -> "gen.writeBoolean($L)";
                case CHAR, BYTE -> "gen.writeString(String.valueOf($L))";
            };
            serializeMethod.addStatement(writeStatement, code(element.java().read("value")));
            var serializer = builder
                    .addMethod(MethodSpec.constructorBuilder()
                            .addModifiers(Modifier.PROTECTED)
                            .addStatement("super($T.class)", elementType).build())
                    .addMethod(serializeMethod.build())
                    .build();
            return member(element, SERIALIZER_ROLE, generatorConfig.valueSerializer(), serializer, "");
        }

        var delegateType = ParameterizedTypeName.get(generatorConfig.valueSerializer(), ClassName.OBJECT);
        serializeMethod.addStatement("innerSerializer.serialize($L, gen, provider)", code(element.java().read("value")));
        var createContextual = contextualFactory(generatorConfig.valueSerializer(), generatorConfig.serializerProvider(),
                "provider")
                .addStatement("return new $L(provider.findContentValueSerializer($T.class, property))",
                        serializerName, TypeName.get(element.payloadType()));
        if (generatorConfig.contextualViaInterface()) {
            builder.addSuperinterface(generatorConfig.contextualSerializer());
        }
        var serializer = builder
                .addField(FieldSpec.builder(delegateType, "innerSerializer", Modifier.PRIVATE, Modifier.FINAL).build())
                .addMethod(delegatingConstructor(elementType, delegateType, "innerSerializer"))
                .addMethod(createContextual.build())
                .addMethod(serializeMethod.build())
                .build();
        return member(element, SERIALIZER_ROLE, generatorConfig.valueSerializer(), serializer, "null");
    }

    Member generateDeserializer(ValidatedGeneratorElement element) {
        var elementType = TypeName.get(element.element().asType());
        var deserializerName = MemberNames.className(element, DESERIALIZER_ROLE);

        var deserializeMethod = MethodSpec.methodBuilder("deserialize")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(elementType)
                .addParameter(generatorConfig.jsonParser(), "p")
                .addParameter(generatorConfig.deserializationContext(), "ctxt");

        if (generatorConfig.deserializerDeclaresExceptions()) {
            deserializeMethod
                    .addException(ClassName.get("java.io", "IOException"))
                    .addException(ClassName.get(generatorConfig.corePackage(), "JacksonException"));
        }

        // Declared with the payload type rather than var: from the delegate, a char payload would
        // otherwise be a Character, and bind to a factory overload taking Character or Object.
        var payloadType = TypeName.get(element.payloadType());
        var directRead = directRead(element);
        if (directRead.isPresent()) {
            deserializeMethod
                    .addStatement("$T value", payloadType)
                    .beginControlFlow("if ($L)", directRead.get().condition())
                    .addStatement("value = $L", directRead.get().read())
                    .nextControlFlow("else")
                    .addStatement("value = ($T) innerDeserializer.deserialize(p, ctxt)", payloadType.box())
                    .endControlFlow();
        } else {
            deserializeMethod.addStatement("$T value = ($T) innerDeserializer.deserialize(p, ctxt)",
                    payloadType, payloadType.box());
            // Jackson's deserializer for a reference payload can return null for a token that is not JSON
            // null: a LocalDate for "" by default, a String for [] under ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT
            // or [null] under UNWRAP_SINGLE_VALUE_ARRAYS, and any deserializer the application registers,
            // e.g. one reading blank input as null. The domain-primitive is null then, without calling the
            // factory or constructor, as Jackson makes it for JSON null. Jackson's deserializer for a
            // primitive payload never returns null; it reads null as 0 or fails.
            if (!element.isPayloadPrimitive()) {
                deserializeMethod
                        .beginControlFlow("if (value == null)")
                        .addStatement("return null")
                        .endControlFlow();
            }
        }
        deserializeMethod.addStatement("return $L", code(element.java().create("value")));

        var delegateType = ParameterizedTypeName.get(generatorConfig.valueDeserializer(), ClassName.OBJECT);
        var createContextual = contextualFactory(generatorConfig.valueDeserializer(),
                generatorConfig.deserializationContext(), "ctxt")
                .addStatement("return new $L(ctxt.findContextualValueDeserializer(ctxt.constructType($T.class), property))",
                        deserializerName, payloadType);
        var builder = TypeSpec.classBuilder(deserializerName)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .superclass(ParameterizedTypeName.get(generatorConfig.stdDeserializer(), elementType));
        if (generatorConfig.contextualViaInterface()) {
            builder.addSuperinterface(generatorConfig.contextualDeserializer());
        }
        var deserializer = builder
                .addField(FieldSpec.builder(delegateType, "innerDeserializer", Modifier.PRIVATE, Modifier.FINAL).build())
                .addMethod(delegatingConstructor(elementType, delegateType, "innerDeserializer"))
                .addMethod(createContextual.build())
                .addMethod(deserializeMethod.build())
                .build();
        return member(element, DESERIALIZER_ROLE, generatorConfig.valueDeserializer(), deserializer, "null");
    }

    /**
     * The (de)serializer with its shared instance, which the module registers. A delegating one has no delegate:
     * Jackson calls {@code createContextual} on it before the first value, which returns a new instance with one.
     */
    private static Member member(ValidatedGeneratorElement element, String role, ClassName valueType,
                                 TypeSpec implementation, String constructorArgument) {
        var type = ParameterizedTypeName.get(valueType, TypeName.get(element.element().asType()));
        return new Member(implementation, MemberNames.shared(element, role, type,
                CodeBlock.of("new $N($L)", implementation, constructorArgument)));
    }

    private static MethodSpec delegatingConstructor(TypeName elementType, TypeName delegateType, String delegate) {
        return MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PROTECTED)
                .addParameter(delegateType, delegate)
                .addStatement("super($T.class)", elementType)
                .addStatement("this.$N = $N", delegate, delegate)
                .build();
    }

    /**
     * {@code createContextual}, which Jackson calls on the registered instance for every mapper and every
     * property, before the first value is read or written. The (de)serializer it returns carries
     * Jackson's own (de)serializer for the payload type, resolved by that mapper for that property —
     * including whatever the application registered for the payload type, its config overrides, and a
     * {@code @JsonFormat} on the property. Resolved per call rather than cached on the shared
     * instance, so one mapper's resolution never reaches another.
     */
    private MethodSpec.Builder contextualFactory(ClassName valueType, ClassName contextType, String contextName) {
        var builder = MethodSpec.methodBuilder("createContextual")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(valueType, WildcardTypeName.subtypeOf(Object.class)))
                .addParameter(contextType, contextName)
                .addParameter(generatorConfig.beanProperty(), "property");
        if (generatorConfig.contextualViaInterface()) {
            builder.addException(generatorConfig.jsonMappingException());
        }
        return builder;
    }

    /**
     * A payload read straight off the parser, guarded by the token check Jackson's own deserializer for that
     * payload type makes before its own direct read.
     *
     * @param condition true when the current token can be read as-is
     * @param read      the read, valid only where {@code condition} holds
     */
    private record DirectRead(CodeBlock condition, String read) {}

    /**
     * The direct read for a primitive payload, so valid input skips the delegate call. Any other token
     * goes to Jackson's deserializer for the payload type, never to a lenient {@code getValueAs*()}: those
     * turn an object, array or boolean into {@code 0} or {@code 1} and leave the parser inside the
     * unconsumed value. Through the delegate, coercion config, {@code UNWRAP_SINGLE_VALUE_ARRAYS} and
     * {@code MismatchedInputException}s with the property path are Jackson's.
     * <p>
     * Empty for {@code char}: a direct read would need the same one-character-string check Jackson's
     * {@code char} deserializer starts with, so it would save nothing. Empty for {@code String} as well, so
     * that a String deserializer the application registers — trimming, sanitizing, rejecting control
     * characters — applies to String payloads too. Every other payload is always delegated.
     */
    private Optional<DirectRead> directRead(ValidatedGeneratorElement element) {
        if (!(element.payload() instanceof Payload.Primitive primitive)) {
            return Optional.empty();
        }
        var jsonToken = generatorConfig.jsonToken();
        var intToken = CodeBlock.of("p.isExpectedNumberIntToken()");
        var floatToken = CodeBlock.of("p.hasToken($T.VALUE_NUMBER_FLOAT)", jsonToken);
        // Exhaustive over Kind on purpose: no default arm, so adding a primitive kind is a
        // compile error here rather than a silent fall-through to the delegate.
        return switch (primitive.kind()) {
            case INT -> Optional.of(new DirectRead(intToken, "p.getIntValue()"));
            case LONG -> Optional.of(new DirectRead(intToken, "p.getLongValue()"));
            case SHORT -> Optional.of(new DirectRead(intToken, "p.getShortValue()"));
            case BYTE -> Optional.of(new DirectRead(intToken, "p.getByteValue()"));
            case DOUBLE -> Optional.of(new DirectRead(floatToken, "p.getDoubleValue()"));
            case FLOAT -> Optional.of(new DirectRead(floatToken, "p.getFloatValue()"));
            case BOOLEAN -> Optional.of(new DirectRead(
                    CodeBlock.of("p.hasToken($T.VALUE_TRUE) || p.hasToken($T.VALUE_FALSE)", jsonToken, jsonToken),
                    "p.getBooleanValue()"));
            case CHAR -> Optional.empty();
        };
    }

    TypeSpec generateModule(List<TypeName> elementTypes, List<Member> serializers, List<Member> deserializers) {
        var moduleBuilder = TypeSpec.classBuilder(generatorConfig.lazyvalJacksonModuleName())
                .addJavadoc("""
                        Jackson module with a serializer and a deserializer per domain-primitive.
                        <p>
                        The ones of a single domain-primitive are also available on their own, e.g. {@code $N()} and
                        {@code $N()}, to be registered with a module of your own.
                        """, serializers.get(0).shared().accessor(), deserializers.get(0).shared().accessor())
                .addAnnotation(GeneratedStamp.forGenerator(generatorConfig.executingGenerator()))
                .addModifiers(Modifier.PUBLIC)
                .superclass(generatorConfig.simpleModule())
                .addMethod(buildModuleConstructor())
                .addMethod(buildSetupModule(elementTypes, serializers, deserializers));

        serializers.forEach(s -> moduleBuilder.addField(s.shared().field()).addMethod(s.shared().accessor()));
        deserializers.forEach(d -> moduleBuilder.addField(d.shared().field()).addMethod(d.shared().accessor()));
        serializers.forEach(s -> moduleBuilder.addType(s.implementation()));
        deserializers.forEach(d -> moduleBuilder.addType(d.implementation()));

        return moduleBuilder.build();
    }

    /**
     * The CDI bean registering the module with Quarkus' own mapper, if Quarkus' Jackson integration is on the
     * classpath. A class of its own rather than the module itself, so that the module is the same whether or not
     * registration is enabled.
     */
    Optional<TypeSpec> generateQuarkusCustomizer(ClassName module, Generator.Context context) {
        if (!context.isOnClasspath(QUARKUS_OBJECT_MAPPER_CUSTOMIZER.canonicalName())) {
            return Optional.empty();
        }
        return Optional.of(TypeSpec.classBuilder(module.simpleName() + "Customizer")
                .addJavadoc("Registers {@link $T} with the {@code ObjectMapper} of Quarkus.\n", module)
                .addAnnotation(GeneratedStamp.forGenerator(generatorConfig.executingGenerator()))
                .addAnnotation(AnnotationSpec.builder(ClassName.get("jakarta.inject", "Singleton")).build())
                .addModifiers(Modifier.PUBLIC)
                .addSuperinterface(QUARKUS_OBJECT_MAPPER_CUSTOMIZER)
                .addMethod(buildQuarkusCustomizer(module))
                .build());
    }

    private MethodSpec buildModuleConstructor() {
        var versionClass = ClassName.get(generatorConfig.corePackage(), "Version");
        return MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addStatement("super($S, $T.unknownVersion())", generatorConfig.lazyvalJacksonModuleName(), versionClass)
                .build();
    }

    private MethodSpec buildSetupModule(List<TypeName> elementTypes, List<Member> serializers,
                                        List<Member> deserializers) {
        var builder = MethodSpec.methodBuilder("setupModule")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(generatorConfig.setupContext(), "context")
                .returns(TypeName.VOID)
                .addStatement("super.setupModule(context)")
                .addStatement("$T sers = new $T()", generatorConfig.simpleSerializers(), generatorConfig.simpleSerializers())
                .addStatement("$T desers = new $T()", generatorConfig.simpleDeserializers(), generatorConfig.simpleDeserializers());

        for (int i = 0; i < serializers.size(); i++) {
            builder.addStatement("sers.addSerializer($T.class, $N())",
                    elementTypes.get(i), serializers.get(i).shared().accessor());
        }
        for (int i = 0; i < deserializers.size(); i++) {
            builder.addStatement("desers.addDeserializer($T.class, $N())",
                    elementTypes.get(i), deserializers.get(i).shared().accessor());
        }

        return builder
                .addStatement("context.addSerializers(sers)")
                .addStatement("context.addDeserializers(desers)")
                .build();
    }

    private MethodSpec buildQuarkusCustomizer(ClassName module) {
        return MethodSpec.methodBuilder("customize")
                .addAnnotation(OVERRIDE_ANNOTATION)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(generatorConfig.objectMapper(), "objectMapper")
                .returns(TypeName.VOID)
                .addStatement("objectMapper.registerModule(new $T())", module)
                .build();
    }
}
