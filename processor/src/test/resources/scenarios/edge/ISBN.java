package scenarios.edge;

import com.qualityminds.lazyval.LazyValue;

/**
 * Gets the same per-type member names as {@code scenarios.java.Isbn}, e.g. {@code isbnAdapter()}, as the casing of the
 * leading capitals is not kept.
 */
@LazyValue
public record ISBN(String value) {}
