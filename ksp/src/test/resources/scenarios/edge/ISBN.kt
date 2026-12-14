package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/**
 * Gets the same per-type member names as `scenarios.kotlin.Isbn`, e.g. `isbnAdapter()`, as the casing of the leading
 * capitals is not kept.
 */
@LazyValue
class ISBN(val value: String)
