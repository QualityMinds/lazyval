package com.qualityminds.lazyval.integration.modulith.order.domain

import com.qualityminds.lazyval.integration.modulith.order.OrderCancelled
import com.qualityminds.lazyval.integration.modulith.order.OrderLine
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.modulith.order.OrderPlaced
import com.qualityminds.lazyval.integration.shared.EMail
import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Version

/**
 * The order aggregate: a customer's books, from placement to cancellation.
 *
 * @property version `null` until first saved. The order number is assigned by the domain, so this is how
 * Spring Data tells a new order (insert) from an existing one (update).
 */
internal data class Order(
    @Id val number: OrderNumber,
    val customer: EMail,
    val placedOn: OrderDate,
    val status: OrderStatus,
    val lines: List<OrderLine>,
    @Version val version: Int? = null,
) {

    init {
        require(lines.isNotEmpty()) { "An order needs at least one line" }
    }

    fun cancel(): Order {
        check(status == OrderStatus.PLACED) { "Order ${number.value} is $status and cannot be cancelled" }
        return copy(status = OrderStatus.CANCELLED)
    }

    fun placed() = OrderPlaced(number, customer, lines)

    fun cancelled() = OrderCancelled(number, lines)

    companion object {
        fun place(customer: EMail, lines: List<OrderLine>) =
            Order(OrderNumber.random(), customer, OrderDate.today(), OrderStatus.PLACED, lines)
    }
}
