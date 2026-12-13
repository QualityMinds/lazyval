package com.qualityminds.lazyval.integration.modulith.order.boundary.http;

import com.qualityminds.lazyval.integration.modulith.order.OrderNumber;
import com.qualityminds.lazyval.integration.modulith.order.application.Orders;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class OrderController {

    private final Orders orders;
    private final RestMapper mapper;

    public OrderController(Orders orders, RestMapper mapper) {
        this.orders = orders;
        this.mapper = mapper;
    }

    @GetMapping("/orders/{orderNumber}")
    public OrderDto getOrder(@PathVariable OrderNumber orderNumber){
        return mapper.toDto(orders.findSingle(orderNumber));
    }

    @GetMapping("/orders/")
    public List<OrderDto> getOrdersByIsbn(@RequestParam Isbn isbn){
        return mapper.toDto(orders.findByIsbn(isbn));
    }

    @PostMapping
    public OrderDto placeOrder(@RequestBody CreateOrderDto dto){
        return mapper.toDto(orders.place(mapper.toDomain(dto)));
    }

}
