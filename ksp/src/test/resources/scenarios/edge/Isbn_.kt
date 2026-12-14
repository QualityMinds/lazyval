package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/**
 * Gets other per-type function names than `scenarios.kotlin.Isbn`, e.g. `isbn_Adapter()`, but the same property:
 * `ISBN_ADAPTER`.
 */
@LazyValue
class Isbn_(val value: String)
