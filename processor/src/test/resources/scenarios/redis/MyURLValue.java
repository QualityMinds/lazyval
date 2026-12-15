package scenarios.lettuce;

import com.qualityminds.lazyval.LazyValue;

/** Has an acronym in the middle, so its per-type field gets a word boundary after the acronym: MY_URL_VALUE_CODEC. */
@LazyValue
public record MyURLValue(String value) {}
