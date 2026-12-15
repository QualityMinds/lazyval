package scenarios.edge;

import com.qualityminds.lazyval.LazyValue;

/**
 * Gets the payload converter {@code ISBN_REDIS_READ_CONVERTER}, which the Redis converter of {@code scenarios.java.Isbn}
 * is named, too.
 */
@LazyValue
public record IsbnRedis(String value) {}
