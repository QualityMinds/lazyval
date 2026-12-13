package com.qualityminds.lazyval.integration.modulith.order.application

import com.qualityminds.lazyval.integration.modulith.order.OrderLine
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.modulith.order.domain.Order
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderRepository
import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
internal class Orders(private val orderRepository: OrderRepository) {

    @Transactional
    fun place(newOrder: CreateOrder): Order =
        Order.place(newOrder.customer, newOrder.lines).also(orderRepository::save)

    @Transactional(readOnly = true)
    fun findSingle(number: OrderNumber): Order =
        orderRepository.findByNumber(number) ?: throw NoSuchElementException("No order ${number.value}")

    @Transactional(readOnly = true)
    fun findByIsbn(isbn: Isbn): List<Order> = orderRepository.findByIsbn(isbn)

    data class CreateOrder(val customer: EMail, val lines: List<OrderLine>)
}
