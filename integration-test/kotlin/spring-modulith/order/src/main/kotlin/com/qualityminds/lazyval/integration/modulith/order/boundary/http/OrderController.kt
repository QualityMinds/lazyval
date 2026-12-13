package com.qualityminds.lazyval.integration.modulith.order.boundary.http

import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.modulith.order.application.Orders
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.web.bind.annotation.*

@RestController
internal class OrderController(private val orders: Orders, private val mapper: RestMapper) {

    @GetMapping("/orders/{orderNumber}")
    fun getOrder(@PathVariable orderNumber: OrderNumber): OrderDto =
        mapper.toDto(orders.findSingle(orderNumber))

    @GetMapping("/orders/")
    fun getOrdersByIsbn(@RequestParam isbn: Isbn): List<OrderDto> =
        mapper.toDto(orders.findByIsbn(isbn))

    @PostMapping
    fun placeOrder(@RequestBody dto: CreateOrderDto): OrderDto =
        mapper.toDto(orders.place(mapper.toDomain(dto)))
}
