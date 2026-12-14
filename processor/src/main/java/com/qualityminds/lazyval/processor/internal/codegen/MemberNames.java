package com.qualityminds.lazyval.processor.internal.codegen;

import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeName;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Names for the public per-type members of a generated class, such as {@code LazyvalCassandraCodecs.isbnCodec()}:
 * the domain-primitive's flat name in lower camel case, followed by the member's role, e.g. {@code Codec}.
 * <p>
 * The role keeps a name clear of keywords and of the class's other members, e.g. {@code all()} or an inherited
 * {@code hashCode()}, so only two types sharing a name can clash; {@link #unique} reports that.
 * <p>
 * Most of these members hand out a {@link #shared shared instance} held in a private field, named in upper snake case:
 * {@code ISBN_CODEC}.
 */
public final class MemberNames {

    private static final Pattern WORD_BOUNDARY = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])");

    private MemberNames() {
    }

    /**
     * A shared instance in a private static field, e.g. {@code ISBN_CODEC}, and the public static method handing it
     * out, e.g. {@code isbnCodec()}.
     *
     * @param field    the field, to be added to the same class as the accessor
     * @param accessor the method
     */
    public record SharedInstance(FieldSpec field, MethodSpec accessor) {}

    /**
     * A shared instance in a private static field, e.g. {@code ISBN_CODEC}, and the public static method handing it
     * out, e.g. {@code isbnCodec()}.
     *
     * @param element     the domain-primitive
     * @param role        what the member hands out, in upper camel case, e.g. {@code Codec}
     * @param type        the type both field and accessor are declared with, the framework's interface
     * @param initializer creates the instance
     * @return the field and its accessor
     */
    public static SharedInstance shared(ValidatedGeneratorElement element, String role, TypeName type,
                                        CodeBlock initializer) {
        String name = of(element, role);
        FieldSpec field = FieldSpec.builder(type, constantCase(name), Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer(initializer)
                .build();
        MethodSpec accessor = MethodSpec.methodBuilder(name)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(type)
                .addStatement("return $N", field)
                .build();
        return new SharedInstance(field, accessor);
    }

    /**
     * {@code IdsProductId} → {@code idsProductIdCodec}, {@code URLValue} → {@code urlValueCodec},
     * {@code EMail} → {@code eMailCodec}.
     *
     * @param element the domain-primitive
     * @param role    what the member hands out, in upper camel case, e.g. {@code Codec}
     * @return the member name
     */
    public static String of(ValidatedGeneratorElement element, String role) {
        return baseName(element) + role;
    }

    /**
     * Reports every name two or more types would share: a class with duplicate members does not compile. Grouped by
     * the field name, which also catches flat names differing only in an underscore, e.g. {@code IsbnX} and
     * {@code Isbn_X}.
     *
     * @param elements  the domain-primitives getting members
     * @param context   where errors are reported
     * @param generator the generator reporting them
     * @return {@code true} if every name is unique
     */
    public static boolean unique(Iterable<ValidatedGeneratorElement> elements, Generator.Context context,
                                 Generator generator) {
        Map<String, List<ValidatedGeneratorElement>> byName = new TreeMap<>();
        for (ValidatedGeneratorElement element : elements) {
            byName.computeIfAbsent(constantCase(baseName(element)), k -> new ArrayList<>()).add(element);
        }
        boolean unique = true;
        for (var clashing : byName.values()) {
            if (clashing.size() > 1) {
                List<String> types = clashing.stream().map(element -> element.name().canonicalName()).toList();
                context.logError(generator, "types " + types + " would share the name '" + baseName(clashing.get(0))
                        + "' in the generated code; rename one of them");
                unique = false;
            }
        }
        return unique;
    }

    /** {@code isbnCodec} → {@code ISBN_CODEC}, {@code eMailCodec} → {@code E_MAIL_CODEC}. */
    private static String constantCase(String name) {
        return WORD_BOUNDARY.matcher(name).replaceAll("_").toUpperCase(Locale.ROOT);
    }

    /**
     * The flat name with its leading capitals lowered, except for the one starting the next word:
     * {@code Isbn} → {@code isbn}, {@code ISBN} → {@code isbn}, {@code URLValue} → {@code urlValue}.
     */
    private static String baseName(ValidatedGeneratorElement element) {
        String name = element.name().flatName();
        int capitals = 0;
        while (capitals < name.length() && Character.isUpperCase(name.charAt(capitals))) {
            capitals++;
        }
        boolean nextWord = capitals > 1 && capitals < name.length() && Character.isLowerCase(name.charAt(capitals));
        int lowered = nextWord ? capitals - 1 : capitals;
        return name.substring(0, lowered).toLowerCase(Locale.ROOT) + name.substring(lowered);
    }
}
