package com.qualityminds.lazyval.testkit;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;

/**
 * A file a run generated, named the way an {@link Approval} names it: by its {@link Kind} and its slash-separated
 * path relative to the output root of that kind, package directories included. So two files of the same name in
 * different packages, or a file in the wrong package, are told apart.
 * <p>
 * Equality covers kind and path only. A file in the result of a run also carries its {@link #content()}, which an
 * expectation built with {@link #javaSource}, {@link #kotlinSource}, {@link #resource} or {@link #serviceLoader}
 * leaves out, so the two still compare equal.
 *
 * @param kind    what sort of file it is, which decides the output root its path is relative to
 * @param path    slash-separated path relative to that output root, e.g. {@code "test/jpa/QuantityConverter.java"}
 * @param content the text of the file, decoded as UTF-8, in a result of a run; {@code null} in an expectation
 */
public record GeneratedFile(Kind kind, String path, @Nullable String content) implements Comparable<GeneratedFile> {

    private static final Comparator<GeneratedFile> ORDER =
            Comparator.comparing(GeneratedFile::kind).thenComparing(GeneratedFile::path);

    /** What sort of file a run generated, and so which output root its path is relative to. */
    public enum Kind {
        /**
         * A Java source: under {@code SOURCE_OUTPUT} ({@code build/generated/}) for the annotation processor, under
         * {@code build/generated/ksp/java/} for KSP. Matches an {@link Approval.JavaSource}.
         */
        JAVA_SOURCE,
        /** A Kotlin source under {@code build/generated/ksp/kotlin/}; KSP only. Matches an {@link Approval.KotlinSource}. */
        KOTLIN_SOURCE,
        /**
         * Any other file: under {@code CLASS_OUTPUT} ({@code build/classes/}) for the annotation processor, under
         * {@code build/generated/ksp/resources/} for KSP. Matches an {@link Approval.Resource} or
         * {@link Approval.ServiceLoader}.
         */
        RESOURCE
    }

    /** Canonical constructor; rejects a null kind or path. */
    public GeneratedFile {
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(path, "path must not be null");
    }

    /**
     * An expected file, without content.
     * @param kind what sort of file it is
     * @param path slash-separated path relative to the output root of that kind
     */
    public GeneratedFile(Kind kind, String path) {
        this(kind, path, null);
    }

    /**
     * An expected Java source.
     * @param path slash-separated path relative to the Java-source output root, e.g. {@code "test/a/Dup.java"}
     * @return the expected file
     */
    public static GeneratedFile javaSource(String path) {
        return new GeneratedFile(Kind.JAVA_SOURCE, path);
    }

    /**
     * An expected Kotlin source; only KSP generates these.
     * @param path slash-separated path relative to the Kotlin-source output root, e.g. {@code "test/a/Dup.kt"}
     * @return the expected file
     */
    public static GeneratedFile kotlinSource(String path) {
        return new GeneratedFile(Kind.KOTLIN_SOURCE, path);
    }

    /**
     * An expected resource.
     * @param path slash-separated path relative to the resource output root, e.g. {@code "META-INF/lazyval.properties"}
     * @return the expected file
     */
    public static GeneratedFile resource(String path) {
        return new GeneratedFile(Kind.RESOURCE, path);
    }

    /**
     * An expected {@code META-INF/services} registration, the resource an {@link Approval.ServiceLoader} matches.
     * @param interfaceFqn fully-qualified name of the service interface
     * @return the expected file at {@code META-INF/services/<interfaceFqn>}
     */
    public static GeneratedFile serviceLoader(String interfaceFqn) {
        return resource("META-INF/services/" + interfaceFqn);
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof GeneratedFile file && kind == file.kind && path.equals(file.path);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, path);
    }

    @Override
    public int compareTo(GeneratedFile other) {
        return ORDER.compare(this, other);
    }

    /** The factory call that builds this expectation, e.g. {@code javaSource(test/a/Dup.java)}; never the content. */
    @Override
    public String toString() {
        var factory = switch (kind) {
            case JAVA_SOURCE -> "javaSource";
            case KOTLIN_SOURCE -> "kotlinSource";
            case RESOURCE -> "resource";
        };
        return factory + "(" + path + ")";
    }
}
