package scenarios.edge

import com.qualityminds.lazyval.LazyValue

/** A factory named after a Kotlin keyword. The constructor is private, so there is no other way in. */
@LazyValue
class KeywordFactory private constructor(val value: String) {

    companion object {
        @JvmStatic
        fun `in`(value: String): KeywordFactory = KeywordFactory(value)
    }
}
