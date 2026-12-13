package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.LazyValue
import com.qualityminds.lazyval.integration.shared.Quantity

/**
 * How many copies of a book are available. Unlike [Quantity] it can be zero.
 */
@LazyValue
internal data class StockLevel(val value: Int) {

    init {
        require(value >= 0) { "Stock level must not be negative, was: $value" }
    }

    fun covers(quantity: Quantity): Boolean = value >= quantity.value.value

    operator fun plus(quantity: Quantity) = StockLevel(Math.addExact(value, quantity.value.value))

    operator fun minus(quantity: Quantity) = StockLevel(value - quantity.value.value)
}
