package com.qualityminds.lazyval.integration.modulith.order.domain

import com.qualityminds.lazyval.LazyValue
import java.time.LocalDate

/**
 * The day an order was placed.
 */
@LazyValue
internal data class OrderDate(val value: LocalDate) {

    init {
        require(value <= LocalDate.now()) { "Order date must not be in the future" }
    }

    companion object {
        fun today() = OrderDate(LocalDate.now())
    }
}
