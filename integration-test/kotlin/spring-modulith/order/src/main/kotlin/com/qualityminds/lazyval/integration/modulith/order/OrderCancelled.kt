package com.qualityminds.lazyval.integration.modulith.order

/**
 * Published when a placed order has been canceled. Carries the lines, so that listeners can undo what they did
 * for [OrderPlaced] without asking the order module.
 */
data class OrderCancelled(val orderNumber: OrderNumber, val lines: List<OrderLine>)
