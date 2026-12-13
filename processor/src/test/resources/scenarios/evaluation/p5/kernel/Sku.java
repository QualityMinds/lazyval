package scenarios.evaluation.p5.kernel;

import com.qualityminds.lazyval.LazyValue;

/** A domain-primitive of the shared kernel, a module built on its own with the same base package. */
@LazyValue
public record Sku(String value) {
}
