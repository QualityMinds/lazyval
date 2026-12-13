package com.qualityminds.lazyval.integration.modulith.order

/**
 * Thrown by a listener of [OrderPlaced] that cannot accept the order, e.g. because a book is out of stock.
 *
 * It belongs to the order module, so that listening modules depend on the order module and not the other way
 * around: Spring Modulith rejects cycles between modules.
 */
class OrderRejectedException(val orderNumber: OrderNumber, reason: String) :
    RuntimeException("Order ${orderNumber.value} rejected: $reason")
