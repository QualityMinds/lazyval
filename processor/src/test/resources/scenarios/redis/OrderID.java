package scenarios.lettuce;

import com.qualityminds.lazyval.LazyValue;

/** Ends with an acronym, so its per-type field gets a word boundary between the acronym and the role: ORDER_ID_CODEC. */
@LazyValue
public record OrderID(String value) {}
