package com.qualityminds.lazyval.integration.modulith.order.domain

import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.shared.Isbn

internal interface OrderRepository {

    fun save(order: Order)

    fun findByNumber(number: OrderNumber): Order?

    fun findByIsbn(isbn: Isbn): List<Order>
}
