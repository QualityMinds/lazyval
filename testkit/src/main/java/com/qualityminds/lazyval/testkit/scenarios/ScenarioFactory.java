package com.qualityminds.lazyval.testkit.scenarios;

import com.qualityminds.lazyval.testkit.dependencies.Dependency;
import com.qualityminds.lazyval.testkit.internal.Versions;
import org.eclipse.collections.api.collection.ImmutableCollection;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ImmutableList;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.StreamSupport;

import static org.eclipse.collections.impl.collector.Collectors2.toImmutableList;

/**
 * Provides a nicer API to create scenarios by placing optional settings behind a Builder-pattern and
 * @param <T> the type of the scenario to create
 */
public class ScenarioFactory<T extends Scenario> {
    private final String name;
    private final ImmutableCollection<Path> sources;
    private final java.util.function.Function<Scenario.Descriptor, T> constructionFunction;
    private ImmutableCollection<Path> librarySources = Lists.immutable.empty();
    private ImmutableList<Dependency> dependencies = Lists.immutable.empty(); // keep dependencies in order
    private int jvmTarget = Versions.LAZYVAL_JVM_TARGET;
    private final Map<String, String> options = new HashMap<>();

    /**
     * Derives a display name from a classpath-relative source path by taking the filename segment
     * (everything after the last slash). Used by {@code ofSingle(...)} factories to keep scenario
     * call-sites terse.
     *
     * @param sourcePath classpath-relative path of a source file, e.g. {@code "scenarios/java/Quantity.java"}
     * @return the filename segment (no directory prefix), e.g. {@code "Quantity.java"}
     */
    protected static String deriveName(String sourcePath) {
        int slash = sourcePath.lastIndexOf('/');
        return slash < 0 ? sourcePath : sourcePath.substring(slash + 1);
    }

    /**
     * Returns the name of the scenario this factory should build.
     * <p>
     * Convenience method to access the name from test definitions before actually running the scenario and thus
     * building from the factory.
     * @return the name of the scenario
     */
    public String name(){
        return name;
    }

    @SuppressWarnings("doclint:accessibility,missing")
    protected ScenarioFactory(java.util.function.Function<Scenario.Descriptor, T> constructionFunction, String name, String... sources) {
        this.name = name;
        this.sources = Arrays.stream(sources)
                .map(Scenario::loadSource)
                .collect(toImmutableList());
        // this function is needed to call either the Java- or the Kotlin-typed constructor from the respective
        // factory-methods
        this.constructionFunction = constructionFunction;
        // set default
        options.put("lazyval.generators.basePackage", "test");
    }

    /**
     * Configures the classpath-dependencies to be used for the scenario.
     * @param dependencies dependencies to use
     * @return this scenario factory
     */
    public ScenarioFactory<T> withDependencies(Dependency... dependencies) {
        Objects.requireNonNull(dependencies);
        if (dependencies.length == 0) {
            throw new IllegalArgumentException("At least one dependency must be provided");
        }
        this.dependencies = Lists.immutable.of(dependencies);
        return this;
    }

    /**
     * Configures additional classpath-dependencies for the scenario.
     * @param dependencies dependencies to use
     * @return this scenario factory
     */
    public ScenarioFactory<T> withDependencies(Iterable<Dependency> dependencies) {
        Objects.requireNonNull(dependencies);
        return withDependencies(StreamSupport.stream(dependencies.spliterator(), false).toArray(Dependency[]::new));
    }

    /**
     * Compiles the given Java sources before the scenario, into classes that join its classpath the way the jar
     * of another module would. That is how a type listed in {@code @LazyvalConfiguration(externalTypes = ...)}
     * reaches the processor: as class files rather than as sources, so the processor sees what a shared domain
     * module would show it.
     * <p>
     * The library is compiled with javac and without annotation processing, against the scenario's
     * dependencies. It fails the run if it does not compile.
     * @param sourcePaths classpath-relative Java sources, e.g. {@code "scenarios/shared/Points.java"}
     * @return this scenario factory
     */
    public ScenarioFactory<T> withJavaLibrary(String... sourcePaths) {
        this.librarySources = Arrays.stream(sourcePaths)
                .map(Scenario::loadSource)
                .collect(toImmutableList());
        return this;
    }

    /**
     * Disables the given generators for this scenario.
     * Convenience method in favor of {@link #withOption(String, String)}.
     * <p>
     * Last wins: overrides disabled generators from {@link #withOption(String, String)}.
     * </p>
     * @param disabledGenerators the generators to disable
     * @return this scenario factory
     */
    public ScenarioFactory<T> withDisabledGenerators(String... disabledGenerators) {
        Objects.requireNonNull(disabledGenerators);
        if(disabledGenerators.length == 0)
            throw new IllegalArgumentException("disabledGenerators must not be empty");
        withOption("lazyval.generators.disable", String.join(",", disabledGenerators));
        return this;
    }

    /**
     * Disables the default base-package (test) configuration which the factory passes down to the scenario.
     * Convenience method in favor of {@link #withOption(String, String)}.
     * @return this scenario factory
     */
    public ScenarioFactory<T> withDisabledBasePackage() {
        options.remove("lazyval.generators.basePackage");
        return this;
    }

    /**
     * Sets the Java version the scenario is compiled for. Without it, that is Lazyval's baseline, Java 17, the
     * lowest version a consumer of a generator can be on. Raise it when the scenario's sources or the generated
     * code need a newer Java's syntax or JDK API, e.g. for a generator whose framework requires Java 21.
     * <p>
     * Every compiler of the run gets the same target:
     * <ul>
     *     <li>javac {@code --release}, for the scenario, its {@link #withJavaLibrary library} and, in the Kotlin
     *     toolchain, the Java sources KSP generated;</li>
     *     <li>kotlinc {@code -jvm-target} and {@code -Xjdk-release}, so Kotlin code is checked against that
     *     version's JDK API, as javac's {@code --release} does;</li>
     *     <li>KSP's JVM target.</li>
     * </ul>
     * A dependency compiled for a newer Java does not need a higher target by itself: javac reads its class files
     * at any target, and fails only once code uses API or syntax the target lacks.
     * <p>
     * The last call wins. The target must lie between Lazyval's baseline and the version of the JDK running the
     * tests, otherwise {@link #build()} fails; for a Kotlin scenario, the Testkit's Kotlin compiler must support
     * it as well, otherwise the run fails.
     * @param jvmTarget the Java feature version, e.g. {@code 21}
     * @return this scenario factory
     */
    public ScenarioFactory<T> withJvmTarget(int jvmTarget) {
        this.jvmTarget = jvmTarget;
        return this;
    }

    /**
     * Appends/Overrides an additional processor-option to the scenario.
     * Last wins: overrides disabled generators from {@link #withDisabledGenerators(String...)}.
     * @param key the processor option key
     * @param value the option value
     * @return this scenario factory
     */
    public ScenarioFactory<T> withOption(String key, String value) {
        // null-checks needed for cases where JSpecify is not used.
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(value, "value must not be null");
        options.put(key, value);
        return this;
    }

    /**
     * Builds the scenario.
     * @return scenario to be used by testkit
     */
    public T build() {
        var descriptor = new Scenario.Descriptor(name, sources, librarySources, dependencies, Maps.immutable.ofMap(options), jvmTarget);
        return constructionFunction.apply(descriptor);
    }
}
