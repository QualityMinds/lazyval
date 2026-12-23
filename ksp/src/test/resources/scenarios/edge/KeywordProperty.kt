package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/** A property named after a Kotlin keyword, which only backticks make readable. */
@LazyValue
data class KeywordProperty(val `when`: String)
