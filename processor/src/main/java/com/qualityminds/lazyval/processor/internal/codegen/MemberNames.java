package com.qualityminds.lazyval.processor.internal.codegen;

import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.TypeName;
import com.qualityminds.lazyval.processor.spi.Generator;
import com.qualityminds.lazyval.processor.spi.ValidatedGeneratorElement;

import javax.lang.model.element.Modifier;
import java.util.*;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/**
 * Names for the public per-type members of a generated class, such as {@code LazyvalCassandraCodecs.ISBN_CODEC}.
 * <p>
 * Most of these members are a {@link #shared shared instance} in a public field, named in upper snake case like the
 * frameworks' own, e.g. {@code TypeCodecs.TEXT}: the domain-primitive's flat name followed by the member's role, e.g.
 * {@code Codec}, see {@link #field}. The instance is of a private nested class named after the
 * {@link #className flat name}: {@code IsbnCodec}. MongoDB's are methods instead, in lower camel case, see
 * {@link #method}.
 * <p>
 * The role keeps a name clear of keywords and of the class's other members, so only the members of different types
 * can clash; {@link #unique} and {@link #uniqueMethods} report that.
 */
public final class MemberNames {

    // before a capital following a lower-case letter or digit, and before the capital starting a word after an acronym
    private static final Pattern WORD_BOUNDARY = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");

    private MemberNames() {
    }

    /**
     * A shared instance in a public static field, e.g. {@code ISBN_CODEC}.
     *
     * @param element     the domain-primitive
     * @param role        what the field holds, in upper camel case, e.g. {@code Codec}
     * @param type        the type the field is declared with, the framework's interface
     * @param initializer creates the instance
     * @return the field
     */
    public static FieldSpec shared(ValidatedGeneratorElement element, String role, TypeName type,
                                   CodeBlock initializer) {
        return FieldSpec.builder(type, field(element, role), Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
                .initializer(initializer)
                .build();
    }

    /**
     * {@code IdsProductId} → {@code IDS_PRODUCT_ID_CODEC}, {@code URLValue} → {@code URL_VALUE_CODEC},
     * {@code OrderID} → {@code ORDER_ID_CODEC}, {@code EMail} → {@code E_MAIL_CODEC}.
     *
     * @param element the domain-primitive
     * @param role    what the field holds, in upper camel case, e.g. {@code Codec}
     * @return the field name
     */
    public static String field(ValidatedGeneratorElement element, String role) {
        return WORD_BOUNDARY.matcher(className(element, role)).replaceAll("_").toUpperCase(Locale.ROOT);
    }

    /**
     * {@code IdsProductId} → {@code idsProductIdCodec}, {@code URLValue} → {@code urlValueCodec},
     * {@code EMail} → {@code eMailCodec}.
     *
     * @param element the domain-primitive
     * @param role    what the method hands out, in upper camel case, e.g. {@code Codec}
     * @return the method name
     */
    public static String method(ValidatedGeneratorElement element, String role) {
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
     * Reports every name the {@link #shared fields} of two or more types would share, and returns whether all are
     * unique: a class with duplicate members does not compile. The field and its {@link #className nested class} are
     * checked on their own, as each can clash alone: {@code Isbn_} and {@code ISBN} share only the field
     * {@code ISBN_CODEC} with {@code Isbn}, and {@code IsbnRedis} with {@code ReadConverter} shares both names with
     * {@code Isbn} and {@code RedisReadConverter}.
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
        return report(elements, roles, MemberNames::field, context, generator);
    }

    /**
     * Like {@link #unique}, for {@link #method methods} instead of fields: {@code ISBN} and {@code Isbn} share only
     * the method {@code isbnCodec}.
     *
     * @param elements  the domain-primitives getting members
     * @param roles     the roles of the members
     * @param context   where errors are reported
     * @param generator the generator reporting them
     * @return {@code true} if every name is unique
     */
    public static boolean uniqueMethods(Iterable<ValidatedGeneratorElement> elements, Collection<String> roles,
                                        Generator.Context context, Generator generator) {
        return report(elements, roles, MemberNames::method, context, generator);
    }

    private static boolean report(Iterable<ValidatedGeneratorElement> elements, Collection<String> roles,
                                  BiFunction<ValidatedGeneratorElement, String, String> member,
                                  Generator.Context context, Generator generator) {
        // each name to the types whose members would get it, one map per namespace
        Map<String, SortedSet<String>> members = new TreeMap<>();
        Map<String, SortedSet<String>> classes = new TreeMap<>();
        for (ValidatedGeneratorElement element : elements) {
            String type = element.name().canonicalName();
            for (String role : roles) {
                members.computeIfAbsent(member.apply(element, role), k -> new TreeSet<>()).add(type);
                classes.computeIfAbsent(className(element, role), k -> new TreeSet<>()).add(type);
            }
        }
        Set<Set<String>> reported = new HashSet<>();
        // members first: a clash is reported by the name users refer to
        List.of(members, classes).forEach(names -> names.forEach((name, types) -> {
            if (types.size() > 1 && reported.add(types)) {
                context.logError(generator, "types " + types + " would share the name '" + name
                        + "' in the generated code; rename one of them");
            }
        }));
        return reported.isEmpty();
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
