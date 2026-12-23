package scenarios.edge.`in`

import com.qualityminds.lazyval.LazyValue

/**
 * Keywords on every step to the wrapped value and back: the property, the value class's own property, its
 * factory, and the package it is qualified with. `in` is a common package name in a hexagonal architecture.
 */
@LazyValue
class KeywordValueClassPayload(val `object`: Level)

@JvmInline
value class Level private constructor(val `val`: Int) {

    companion object {
        fun `is`(level: Int): Level = Level(level)
    }
}
