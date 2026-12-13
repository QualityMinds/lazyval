package com.qualityminds.lazyval.integration.modulith.order.application;

import com.qualityminds.lazyval.integration.modulith.order.OrderLine;
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber;
import com.qualityminds.lazyval.integration.modulith.order.domain.Order;
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderRepository;
import com.qualityminds.lazyval.integration.shared.EMail;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class Orders {

    private final OrderRepository orderRepository;

    Orders(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional
    public Order place(CreateOrder newOrder) {
        var entity = Order.place(newOrder.customer(), newOrder.lines());
        orderRepository.save(entity);
        return entity;
    }

    @Transactional(readOnly = true)
    public Order findSingle(OrderNumber number) {
        return orderRepository.findByNumber(number).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<Order> findByIsbn(Isbn isbn) {
        return orderRepository.findByIsbn(isbn);
    }

    public record CreateOrder(EMail customer, List<OrderLine> lines){

        public CreateOrder{
            Objects.requireNonNull(customer);
            Objects.requireNonNull(lines);
        }

    }
}
