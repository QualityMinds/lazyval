package scenarios.edge;

import com.qualityminds.lazyval.LazyValue;

/**
 * Gets other per-type method names than {@code scenarios.java.Isbn}, e.g. {@code isbn_Adapter()}, but the same field:
 * {@code ISBN_ADAPTER}.
 */
@LazyValue
public record Isbn_(String value) {}
