package com.qualityminds.lazyval.integration.modulith.order.boundary.http

import com.qualityminds.lazyval.integration.modulith.order.OrderLine
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderDate
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderStatus
import com.qualityminds.lazyval.integration.shared.EMail

internal data class OrderDto(
    val number: OrderNumber,
    val customer: EMail,
    val placedOn: OrderDate,
    val status: OrderStatus,
    val lines: List<OrderLine>,
)
