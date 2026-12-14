package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/**
 * Gets the payload converter `isbnRedisReadConverter()`, which the Redis converter of `scenarios.kotlin.Isbn` is
 * named, too.
 */
@LazyValue
class IsbnRedis(val value: String)
