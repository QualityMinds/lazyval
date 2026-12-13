package com.qualityminds.lazyval.integration.modulith.order

import com.qualityminds.lazyval.LazyValue
import kotlin.random.Random

/**
 * Identifies an order towards customers and other modules, e.g. `ORD-4F2A9C1B`.
 */
@LazyValue
data class OrderNumber(val value: String) {

    init {
        require(value matches FORMAT) { "Order number must look like ORD-4F2A9C1B, was: $value" }
    }

    companion object {
        private val FORMAT = Regex("ORD-[0-9A-F]{8}")

        fun random() = OrderNumber("ORD-%08X".format(Random.nextInt()))
    }
}
