package com.qualityminds.lazyval.integration.modulith.order.boundary.http

import com.qualityminds.lazyval.integration.modulith.order.OrderLine
import com.qualityminds.lazyval.integration.shared.EMail

internal data class CreateOrderDto(val customer: EMail, val lines: List<OrderLine>)
