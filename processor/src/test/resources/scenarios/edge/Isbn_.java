package scenarios.edge;

import com.qualityminds.lazyval.LazyValue;

/**
 * Gets the same per-type field names as {@code scenarios.java.Isbn}, e.g. {@code ISBN_ADAPTER}, as upper snake case
 * leaves no trace of the underscore, though not the same class names: {@code Isbn_Adapter}.
 */
@LazyValue
public record Isbn_(String value) {}
