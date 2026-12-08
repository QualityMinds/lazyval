package com.qualityminds.lazyval.testkit;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.eclipse.collections.impl.collector.Collectors2.toImmutableList;

/**
 * ADT for test results, distinguishing between Java and Kotlin
 */
// The Java and Kotlin sub-ADTs mirror each other by design — same shape, same nested
// member names (Success, Failure, ApprovalMismatch.Failure, ...). Error-prone flags
// the shared ApprovalMismatch.Failure name as SameNameButDifferent; the parallel is
// intentional and qualifying every reference with Java./Kotlin. would hurt readability
// more than it helps.
@SuppressWarnings("SameNameButDifferent")
public sealed interface Testresult {

    /**
     * A result that lists the files a successful run generated, and gives access to their content.
     */
    interface WithGeneratedFiles {

        /**
         * Every file the run generated, sorted by kind and path.
         * @return the generated files
         */
        ImmutableList<GeneratedFile> generatedFiles();

        /**
         * The content of one of the {@link #generatedFiles()}, decoded as UTF-8.
         *
         * @param file the file, e.g. {@code GeneratedFile.javaSource("test/a/Dup.java")}
         * @return its content
         * @throws IllegalArgumentException if the run did not generate {@code file}
         * @throws IllegalStateException if this is an expectation rather than the result of a run, which carries no
         *                               content
         */
        default String content(GeneratedFile file) {
            var generated = generatedFiles().detect(file::equals);
            if (generated == null) {
                throw new IllegalArgumentException(file + " was not generated; the run generated " + generatedFiles());
            }
            var content = generated.content();
            if (content == null) {
                throw new IllegalStateException("only the result of a run carries the content of its files, not an expectation");
            }
            return content;
        }
    }

    // Groovy (and raw Java) can hand a list of Strings where GeneratedFiles belong; the result would never equal a
    // run's, so such an expectation fails here, saying what to write instead.
    private static ImmutableList<GeneratedFile> checkedFiles(ImmutableList<GeneratedFile> files) {
        Objects.requireNonNull(files);
        for (Object file : files) {
            if (!(file instanceof GeneratedFile)) {
                throw new IllegalArgumentException("expected GeneratedFile elements, got "
                        + (file == null ? "null" : file.getClass().getSimpleName() + " '" + file + "'")
                        + "; name each file with GeneratedFile.javaSource(...), kotlinSource(...), resource(...) or serviceLoader(...)");
            }
        }
        return files;
    }

    // What both of Lazyval's processors warn, word for word, when no generator is active. The Testkit cannot read it
    // from them (their tests use the Testkit), so ApIT and KspIT check that it still matches.
    private static String noActiveGeneratorWarning() {
        return "Lazyval: None of the required classes are available on the classpath! Lazyval will not generate any sources.";
    }

    private static ImmutableList<GeneratedFile> filesOf(Approval... approvals) {
        return Arrays.stream(approvals)
                .map(Testresult::fileOf)
                .collect(toImmutableList());
    }

    private static GeneratedFile fileOf(Approval approval) {
        if (approval instanceof Approval.JavaSource) {
            return GeneratedFile.javaSource(approval.generatedPath());
        }
        if (approval instanceof Approval.KotlinSource) {
            return GeneratedFile.kotlinSource(approval.generatedPath());
        }
        // Resource and ServiceLoader both name a file under the resource root
        return GeneratedFile.resource(approval.generatedPath());
    }

    /**
     * Test result ADT specific to Lazyvals Java annotation processor.
     * <p>
     * Use this to set up the expected result for a test case.
     */
    sealed interface Java extends Testresult {

        /**
         * Compilation was a success, without any warnings.
         * @param generatedFiles every file the run generated (order does not matter)
         */
        record Success(ImmutableList<GeneratedFile> generatedFiles) implements Java, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public Success {
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
            }

            /**
             * Convenience constructor for better interop with Groovy list literals
             * @param generatedFiles every file the run is expected to generate
             */
            public Success(List<GeneratedFile> generatedFiles) {
                this(Lists.immutable.ofAll(generatedFiles));
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public Success(GeneratedFile... generatedFiles) {
                this(Lists.immutable.of(generatedFiles));
            }

            /**
             * The same files, with warnings.
             * @param warnings the warnings the run is expected to report
             * @return a {@code SuccessWithWarnings} expectation
             */
            public SuccessWithWarnings withWarnings(String... warnings) {
                return new SuccessWithWarnings(generatedFiles, Lists.immutable.of(warnings));
            }
        }

        /**
         * Compilation was a success, but warnings were reported.
         * @param generatedFiles every file the run generated (order does not matter)
         * @param warnings the warnings, never empty
         */
        record SuccessWithWarnings(ImmutableList<GeneratedFile> generatedFiles,
                                   ImmutableList<String> warnings) implements Java, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public SuccessWithWarnings {
                Objects.requireNonNull(warnings);
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
                warnings = warnings.toSortedList().toImmutable();
                if(warnings.isEmpty()){
                    throw new IllegalArgumentException("Warnings must not be empty");
                }
            }
        }

        /**
         * Compilation was a success, but nothing was generated by the processor.
         * This is the case when, for instance, none of the classpath-requirements for any generator have been met,
         * or when no generator was active; {@link #noActiveGenerator()} is the expectation for that case.
         * @param warnings the warnings the run reported, possibly none
         */
        record NothingGenerated(ImmutableList<String> warnings) implements Java {
            @SuppressWarnings("doclint:accessibility,missing")
            public NothingGenerated {
                Objects.requireNonNull(warnings);
                warnings = warnings.toSortedList().toImmutable();
            }

            /**
             * Expectation by warnings; {@code new NothingGenerated()} expects a run without any.
             * @param warnings the warnings the run is expected to report
             */
            public NothingGenerated(String... warnings) {
                this(Lists.immutable.of(warnings));
            }

            /**
             * The result of a run in which no generator was active, because the scenario's classpath has the required
             * classes of none of them, or the scenario disabled them: nothing is generated, and Lazyval warns that
             * none of the required classes are available. Spares the test the wording of that warning; a run that
             * reports any other warning as well does not equal it.
             * @return the expectation
             */
            public static NothingGenerated noActiveGenerator() {
                return new NothingGenerated(noActiveGeneratorWarning());
            }
        }

        /**
         * Compilation failed with errors. Usually you don't want to expect this in a test,
         * but the testkit will return this in case of errors.
         * @param errors list of errors
         */
        record Failure(ImmutableList<String> errors) implements Java {
            @SuppressWarnings("doclint:accessibility,missing")
            public Failure {
                Objects.requireNonNull(errors);
                errors = errors.toSortedList().toImmutable();
                if(errors.isEmpty()){
                    throw new IllegalArgumentException("Errors must not be empty");
                }
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public Failure(String error) {
                this(Lists.immutable.of(error));
            }
        }

        /**
         * Compilation succeeded, every requested {@link Approval} matched, <em>and</em> no
         * additional files were generated beyond those covered by the approvals. {@code Approved} is a
         * strict closed-set verdict: a run that produces files outside the approved set yields
         * {@link ApprovalMismatch} carrying one {@link ApprovalMismatch.Failure.UnexpectedFile}
         * per surplus file, not {@code Approved}.
         * <p>
         * Returned by the testkit only when one or more {@link Approval}s were passed to
         * {@link Testkit.Java}.
         *
         * @param generatedFiles every file the run generated; in an {@code Approved} result this is exactly the set of
         *                       files the approvals that were passed in name
         * @param warnings warnings observed during the run; default empty, but assert non-empty if a
         *                 specific warning is expected
         */
        record Approved(ImmutableList<GeneratedFile> generatedFiles,
                        ImmutableList<String> warnings) implements Java, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public Approved {
                Objects.requireNonNull(warnings);
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
                warnings = warnings.toSortedList().toImmutable();
            }

            /**
             * Builds the expected {@code Approved} from the same approvals passed to
             * {@code Testkit.run(...)}. The generated files are derived directly from the definitions: their kind
             * and {@link Approval#generatedPath() generatedPath} — no duplication needed at the call site.
             * <p>
             * Parameter type {@link Approval.ForJava} prevents passing {@link Approval.KotlinSource}:
             * the Java testkit has no Kotlin output to compare against, and the constraint is enforced
             * at compile time.
             *
             * @param approvals the approval definitions used in the run
             * @return an {@code Approved} expectation with no warnings; chain {@link #withWarnings(String...)}
             *         when a specific warning is expected
             */
            public static Approved of(Approval.ForJava... approvals) {
                return new Approved(filesOf(approvals), Lists.immutable.empty());
            }

            /**
             * Collection-accepting overload of {@link #of(Approval.ForJava...)} for Groovy/Kotlin call sites
             * that build their approvals as a {@code List}.
             *
             * @param approvals the approval definitions used in the run
             * @return an {@code Approved} expectation with no warnings
             */
            public static Approved of(Collection<? extends Approval.ForJava> approvals) {
                return of(approvals.toArray(Approval.ForJava[]::new));
            }

            /**
             * Returns a copy of this expectation with the given warnings attached, replacing any
             * warnings already set on this instance.
             *
             * @param warnings warnings expected to be observed during the run
             * @return a new {@code Approved} expectation with the given warnings
             */
            public Approved withWarnings(String... warnings) {
                return new Approved(generatedFiles, Lists.immutable.of(warnings));
            }
        }

        /**
         * Compilation succeeded but the strict-closed-set contract of {@link Approved} was not
         * satisfied:
         * <ul>
         *     <li>{@link Failure.ContentDiffers} - at least one approval differed from the generated content</li>
         *     <li>{@link Failure.FileNotFound} - targeted a path that was not generated</li>
         *     <li>{@link Failure.UnexpectedFile} - the run produced a file no approval was declared for</li>
         * </ul>
         * <p>
         * {@link #toString()} prints a per-failure description so the assertion error in the test
         * runner is immediately useful, including the rendered diff for content failures.
         *
         * @param failures one entry per individual failure (a single run may produce several)
         */
        record ApprovalMismatch(ImmutableList<Failure> failures) implements Java {
            @SuppressWarnings("doclint:accessibility,missing")
            public ApprovalMismatch {
                Objects.requireNonNull(failures);
                if (failures.isEmpty()) {
                    throw new IllegalArgumentException("ApprovalMismatch requires at least one failure");
                }
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public static ApprovalMismatch of(List<Failure> failures) {
                return new ApprovalMismatch(Lists.immutable.ofAll(failures));
            }

            /** A single reason the strict approval contract was not satisfied. */
            public sealed interface Failure {
                /**
                 * The file existed at the expected path but its content differed.
                 *
                 * @param generatedPath the path the approval targeted (relative to the source-output root)
                 * @param renderedDiff the rendered, plain-text diff between actual and expected content,
                 *                     already including a few lines of context around each change
                 */
                record ContentDiffers(String generatedPath, String renderedDiff) implements Failure {}

                /**
                 * No file was generated at the expected path. The list of paths the run actually produced
                 * is included to make the diagnostic message immediately actionable (e.g. spotting a
                 * package-override mistake).
                 *
                 * @param expectedPath the path the approval targeted
                 * @param actualGeneratedPaths every file the run produced, for cross-reference
                 */
                record FileNotFound(String expectedPath,
                                    ImmutableList<String> actualGeneratedPaths) implements Failure {}

                /**
                 * The run generated a file that no {@link Approval} covers. {@link Approved}
                 * is a closed set; surplus files surface here rather than passing silently.
                 *
                 * @param generatedPath the surplus file's path (relative to the source-output root)
                 */
                record UnexpectedFile(String generatedPath) implements Failure {}
            }

            @Override
            public String toString() {
                return failures.stream()
                        .map(ApprovalMismatch::renderFailure)
                        .collect(Collectors.joining(System.lineSeparator() + System.lineSeparator()));
            }

            private static String renderFailure(Failure failure) {
                if (failure instanceof Failure.ContentDiffers cd) {
                    return cd.generatedPath() + ":" + System.lineSeparator() + cd.renderedDiff();
                }
                if (failure instanceof Failure.FileNotFound fnf) {
                    return "expected " + fnf.expectedPath() + " but the run produced " + fnf.actualGeneratedPaths();
                }
                if (failure instanceof Failure.UnexpectedFile uf) {
                    return "unexpected file generated (no approval declared): " + uf.generatedPath();
                }
                throw new IllegalStateException("Unknown failure type: " + failure);
            }
        }
    }

    /**
     * Test result ADT specific to Lazyvals Kotlin KSP2 processor.
     * <p>
     * Use this to set up the expected result for a test case.
     */
    sealed interface Kotlin extends Testresult {
        /**
         * Compilation was a success, without any warnings.
         * @param generatedFiles every file the run generated (order does not matter)
         */
        record Success(ImmutableList<GeneratedFile> generatedFiles) implements Kotlin, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public Success {
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
            }

            /**
             * Convenience constructor for better interop with Groovy list literals
             * @param generatedFiles every file the run is expected to generate
             */
            public Success(List<GeneratedFile> generatedFiles) {
                this(Lists.immutable.ofAll(generatedFiles));
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public Success(GeneratedFile... generatedFiles) {
                this(Lists.immutable.of(generatedFiles));
            }

            /**
             * The same files, with warnings.
             * @param warnings the warnings the run is expected to report
             * @return a {@code SuccessWithWarnings} expectation
             */
            public SuccessWithWarnings withWarnings(String... warnings) {
                return new SuccessWithWarnings(generatedFiles, Lists.immutable.of(warnings));
            }
        }

        /**
         * Compilation was a success, but warnings were reported.
         * @param generatedFiles every file the run generated (order does not matter)
         * @param warnings the warnings, never empty
         */
        record SuccessWithWarnings(ImmutableList<GeneratedFile> generatedFiles,
                                   ImmutableList<String> warnings) implements Kotlin, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public SuccessWithWarnings {
                Objects.requireNonNull(warnings);
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
                warnings = warnings.toSortedList().toImmutable();
                if(warnings.isEmpty()){
                    throw new IllegalArgumentException("Warnings must not be empty");
                }
            }
        }

        /**
         * Compilation was a success, but nothing was generated by the processor.
         * This is the case when, for instance, none of the classpath-requirements for any generator have been met,
         * or when no generator was active; {@link #noActiveGenerator()} is the expectation for that case.
         * @param warnings the warnings the run reported, possibly none
         */
        record NothingGenerated(ImmutableList<String> warnings) implements Kotlin {
            @SuppressWarnings("doclint:accessibility,missing")
            public NothingGenerated {
                Objects.requireNonNull(warnings);
                warnings = warnings.toSortedList().toImmutable();
            }

            /**
             * Expectation by warnings; {@code new NothingGenerated()} expects a run without any.
             * @param warnings the warnings the run is expected to report
             */
            public NothingGenerated(String... warnings) {
                this(Lists.immutable.of(warnings));
            }

            /**
             * The result of a run in which no generator was active, because the scenario's classpath has the required
             * classes of none of them, or the scenario disabled them: nothing is generated, and Lazyval warns that
             * none of the required classes are available. Spares the test the wording of that warning; a run that
             * reports any other warning as well does not equal it.
             * @return the expectation
             */
            public static NothingGenerated noActiveGenerator() {
                return new NothingGenerated(noActiveGeneratorWarning());
            }
        }

        /**
         * Compilation failed with errors. Usually you don't want to expect this in a test,
         * but the testkit will return this in case of errors.
         * @param errors list of errors
         */
        record Failure(ImmutableList<String> errors) implements Kotlin {
            @SuppressWarnings("doclint:accessibility,missing")
            public Failure {
                Objects.requireNonNull(errors);
                errors = errors.toSortedList().toImmutable();
                if(errors.isEmpty()){
                    throw new IllegalArgumentException("Errors must not be empty");
                }
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public Failure(String error) {
                this(Lists.immutable.of(error));
            }
        }

        /**
         * See {@link Java.Approved} — the Kotlin equivalent.
         *
         * @param generatedFiles every file the run generated
         * @param warnings warnings observed during the run
         */
        record Approved(ImmutableList<GeneratedFile> generatedFiles,
                        ImmutableList<String> warnings) implements Kotlin, WithGeneratedFiles {
            @SuppressWarnings("doclint:accessibility,missing")
            public Approved {
                Objects.requireNonNull(warnings);
                generatedFiles = checkedFiles(generatedFiles).toSortedList().toImmutable();
                warnings = warnings.toSortedList().toImmutable();
            }

            /**
             * See {@link Java.Approved#of(Approval.ForJava...)}.
             *
             * @param approvals the approval definitions used in the run
             * @return an {@code Approved} expectation with no warnings
             */
            public static Approved of(Approval.ForKotlin... approvals) {
                return new Approved(filesOf(approvals), Lists.immutable.empty());
            }

            /**
             * Collection-accepting overload of {@link #of(Approval.ForKotlin...)} for Groovy/Kotlin call sites
             * that build their approvals as a {@code List}.
             *
             * @param approvals the approval definitions used in the run
             * @return an {@code Approved} expectation with no warnings
             */
            public static Approved of(Collection<? extends Approval.ForKotlin> approvals) {
                return of(approvals.toArray(Approval.ForKotlin[]::new));
            }

            /**
             * See {@link Java.Approved#withWarnings(String...)}.
             * @param warnings warnings expected to be observed during the run
             * @return a new {@code Approved} expectation with the warnings attached
             */
            public Approved withWarnings(String... warnings) {
                return new Approved(generatedFiles, Lists.immutable.of(warnings));
            }
        }

        /**
         * See {@link Java.ApprovalMismatch} — the Kotlin equivalent.
         * @param failures one entry per individual failure (a single run may produce several)
         */
        record ApprovalMismatch(ImmutableList<Failure> failures) implements Kotlin {
            @SuppressWarnings("doclint:accessibility,missing")
            public ApprovalMismatch {
                Objects.requireNonNull(failures);
                if (failures.isEmpty()) {
                    throw new IllegalArgumentException("ApprovalMismatch requires at least one failure");
                }
            }

            @SuppressWarnings("doclint:accessibility,missing")
            public static Kotlin.ApprovalMismatch of(List<Kotlin.ApprovalMismatch.Failure> failures) {
                return new Kotlin.ApprovalMismatch(Lists.immutable.ofAll(failures));
            }

            /** A single reason the strict approval contract was not satisfied. See {@link Java.ApprovalMismatch.Failure}. */
            public sealed interface Failure {
                /**
                 * See {@link Java.ApprovalMismatch.Failure.ContentDiffers}.
                 * @param generatedPath the path the approval targeted
                 * @param renderedDiff the rendered, plain-text diff between actual and expected content
                 */
                record ContentDiffers(String generatedPath, String renderedDiff) implements Failure {}
                /**
                 * See {@link Java.ApprovalMismatch.Failure.FileNotFound}.
                 * @param expectedPath the path the approval targeted
                 * @param actualGeneratedPaths every file the run produced, for cross-reference
                 */
                record FileNotFound(String expectedPath,
                                    ImmutableList<String> actualGeneratedPaths) implements Failure {}
                /**
                 * See {@link Java.ApprovalMismatch.Failure.UnexpectedFile}.
                 * @param generatedPath the surplus file's path
                 */
                record UnexpectedFile(String generatedPath) implements Failure {}
            }

            @Override
            public String toString() {
                return failures.stream()
                        .map(ApprovalMismatch::renderFailure)
                        .collect(Collectors.joining(System.lineSeparator() + System.lineSeparator()));
            }

            private static String renderFailure(Failure failure) {
                if (failure instanceof Failure.ContentDiffers cd) {
                    return cd.generatedPath() + ":" + System.lineSeparator() + cd.renderedDiff();
                }
                if (failure instanceof Failure.FileNotFound fnf) {
                    return "expected " + fnf.expectedPath() + " but the run produced " + fnf.actualGeneratedPaths();
                }
                if (failure instanceof Failure.UnexpectedFile uf) {
                    return "unexpected file generated (no approval declared): " + uf.generatedPath();
                }
                throw new IllegalStateException("Unknown failure type: " + failure);
            }
        }
    }

}
