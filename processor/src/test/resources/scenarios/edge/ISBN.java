package scenarios.edge;

import com.qualityminds.lazyval.LazyValue;

/**
 * Gets the same per-type member names as {@code scenarios.java.Isbn}, e.g. {@code ISBN_ADAPTER}, as the casing of the
 * leading capitals is not kept.
 */
@LazyValue
public record ISBN(String value) {}
