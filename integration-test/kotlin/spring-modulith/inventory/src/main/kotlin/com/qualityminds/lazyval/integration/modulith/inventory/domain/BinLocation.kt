package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.LazyValue

/**
 * Where a book is stored in the warehouse: aisle, rack and shelf, e.g. `A-03-2`.
 */
@LazyValue
internal data class BinLocation(val value: String) {

    init {
        require(value matches FORMAT) { "Bin location must look like A-03-2, was: $value" }
    }

    private companion object {
        val FORMAT = Regex("""[A-Z]-\d{2}-\d""")
    }
}
