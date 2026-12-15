package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/**
 * Gets the payload converter `ISBN_REDIS_READ_CONVERTER`, which the Redis converter of `scenarios.kotlin.Isbn` is
 * named, too.
 */
@LazyValue
class IsbnRedis(val value: String)
