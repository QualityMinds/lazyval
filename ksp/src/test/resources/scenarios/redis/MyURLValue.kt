package scenarios.lettuce

import com.qualityminds.lazyval.LazyValue

/** Has an acronym in the middle, so its per-type property gets a word boundary after the acronym: MY_URL_VALUE_CODEC. */
@LazyValue
data class MyURLValue(val value: String)
