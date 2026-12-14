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
 * {@code hashCode()}, so only the members of different types can clash; {@link #unique} reports that.
 * <p>
 * Most of these members hand out a {@link #shared shared instance} held in a private field, named in upper snake case:
 * {@code ISBN_CODEC}, of a private nested class named after the {@link #className flat name}: {@code IsbnCodec}.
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
     * The private nested class implementing a member: {@code Ids.ProductId} → {@code IdsProductIdCodec}.
     *
     * @param element the domain-primitive
     * @param role    what the class implements, in upper camel case, e.g. {@code Codec}
     * @return the simple name of the class
     */
    public static String className(ValidatedGeneratorElement element, String role) {
        return element.name().flatName() + role;
    }

    /**
     * Reports every name the members of two or more types would share, for members with a {@link #shared shared
     * instance} of a {@link #className nested class}: a class with duplicate members does not compile. Each of the
     * three names is checked, as each can clash on its own: {@code Isbn} and {@code Isbn_} share only the field
     * {@code ISBN_CODEC}, and {@code IsbnRedis} with {@code ReadConverter} shares all three names with {@code Isbn}
     * and {@code RedisReadConverter}.
     *
     * @param elements  the domain-primitives getting members
     * @param roles     the roles of the members, of all classes the generator writes them to; checked together, they
     *                  would only report a clash across two classes for a role ending in one of the other class
     * @param context   where errors are reported
     * @param generator the generator reporting them
     * @return {@code true} if every name is unique
     */
    public static boolean unique(Iterable<ValidatedGeneratorElement> elements, Collection<String> roles,
                                 Generator.Context context, Generator generator) {
        return report(elements, roles, true, context, generator);
    }

    /**
     * Like {@link #unique}, for accessors building a new instance of a {@link #className nested class} per call,
     * without a field.
     *
     * @param elements  the domain-primitives getting members
     * @param roles     the roles of the members
     * @param context   where errors are reported
     * @param generator the generator reporting them
     * @return {@code true} if every name is unique
     */
    public static boolean uniqueWithoutFields(Iterable<ValidatedGeneratorElement> elements, Collection<String> roles,
                                              Generator.Context context, Generator generator) {
        return report(elements, roles, false, context, generator);
    }

    private static boolean report(Iterable<ValidatedGeneratorElement> elements, Collection<String> roles,
                                  boolean withFields, Generator.Context context, Generator generator) {
        // each name to the types whose members would get it, one map per namespace
        Map<String, SortedSet<String>> accessors = new TreeMap<>();
        Map<String, SortedSet<String>> classes = new TreeMap<>();
        Map<String, SortedSet<String>> fields = new TreeMap<>();
        for (ValidatedGeneratorElement element : elements) {
            String type = element.name().canonicalName();
            for (String role : roles) {
                accessors.computeIfAbsent(of(element, role), k -> new TreeSet<>()).add(type);
                classes.computeIfAbsent(className(element, role), k -> new TreeSet<>()).add(type);
                if (withFields) {
                    fields.computeIfAbsent(constantCase(of(element, role)), k -> new TreeSet<>()).add(type);
                }
            }
        }
        Set<Set<String>> reported = new HashSet<>();
        // accessors first: a clash is reported by the name users call
        List.of(accessors, classes, fields).forEach(names -> names.forEach((name, types) -> {
            if (types.size() > 1 && reported.add(types)) {
                context.logError(generator, "types " + types + " would share the name '" + name
                        + "' in the generated code; rename one of them");
            }
        }));
        return reported.isEmpty();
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
