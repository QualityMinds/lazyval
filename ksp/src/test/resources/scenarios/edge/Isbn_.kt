package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/**
 * Gets the same per-type property names as `scenarios.kotlin.Isbn`, e.g. `ISBN_ADAPTER`, as upper snake case leaves
 * no trace of the underscore, though not the same class names: `Isbn_Adapter`.
 */
@LazyValue
class Isbn_(val value: String)
