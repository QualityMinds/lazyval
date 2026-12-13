package com.qualityminds.lazyval.integration.modulith.order

import com.qualityminds.lazyval.integration.shared.EMail

/**
 * Published when a customer has placed an order.
 *
 * Synchronous listeners run in the transaction that places the order. A listener that cannot accept the order
 * throws [OrderRejectedException], which rolls the whole placement back.
 */
data class OrderPlaced(val orderNumber: OrderNumber, val customer: EMail, val lines: List<OrderLine>)
